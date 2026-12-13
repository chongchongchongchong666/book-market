package com.bookmarket.service.impl;

import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.UserFavorite;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.UserFavoriteMapper;
import com.bookmarket.service.FavoriteService;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.FavoriteVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商品收藏夹业务层实现类
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FavoriteServiceImpl implements FavoriteService {

    /** 收藏 Mapper */
    private final UserFavoriteMapper favoriteMapper;

    /** 商品 Mapper（批量装配收藏列表商品快照） */
    private final BookGoodsMapper goodsMapper;

    /**
     * 收藏/取消收藏切换
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return 切换后是否已收藏
     */
    @Override
    public boolean toggle(Long userId, Long goodsId) {
        UserFavorite exist = favoriteMapper.selectByUserAndGoods(userId, goodsId);
        if (exist != null) {
            // 已收藏 -> 取消收藏
            favoriteMapper.deleteByUserAndGoods(userId, goodsId);
            log.info("取消收藏：userId={}, goodsId={}", userId, goodsId);
            return false;
        }
        UserFavorite favorite = new UserFavorite();
        favorite.setUserId(userId);
        favorite.setGoodsId(goodsId);
        favoriteMapper.insert(favorite);
        log.info("收藏商品：userId={}, goodsId={}", userId, goodsId);
        return true;
    }

    /**
     * 查询收藏状态
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return true 已收藏
     */
    @Override
    public boolean isFavorited(Long userId, Long goodsId) {
        return favoriteMapper.selectByUserAndGoods(userId, goodsId) != null;
    }

    /**
     * 分页查询用户收藏（含商品快照）
     *
     * @param userId   用户ID
     * @param page     页码
     * @param pageSize 每页条数
     * @return 收藏分页结果
     */
    @Override
    public PageResult<FavoriteVO> pageByUser(Long userId, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, pageSize));
        long total = favoriteMapper.countByUser(userId);
        List<UserFavorite> favorites = favoriteMapper.selectPageByUser(userId, (safePage - 1) * safeSize, safeSize);
        // 批量装配商品快照（一次查询 + Map 映射，消除 N+1）
        List<Long> goodsIds = favorites.stream().map(UserFavorite::getGoodsId).distinct().toList();
        Map<Long, BookGoods> goodsMap = goodsIds.isEmpty() ? Map.of()
                : goodsMapper.selectByIds(goodsIds).stream()
                        .collect(Collectors.toMap(BookGoods::getId, Function.identity()));
        List<FavoriteVO> list = favorites.stream().map(f -> {
            FavoriteVO vo = new FavoriteVO();
            vo.setFavoriteId(f.getId());
            vo.setGoodsId(f.getGoodsId());
            vo.setFavoriteTime(f.getCreateTime());
            // 商品已删除/下架时保留收藏记录，页面展示「商品已失效」占位
            vo.setGoods(goodsMap.get(f.getGoodsId()));
            return vo;
        }).toList();
        return new PageResult<>(safePage, safeSize, total, list);
    }
}
