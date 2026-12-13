package com.bookmarket.controller;

import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.FavoriteService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import com.bookmarket.vo.FavoriteVO;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * 商品收藏夹控制器（个人用户端）
 *
 * <p>商品收藏/取消收藏切换、收藏状态查询（详情页爱心按钮）、收藏列表分页。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class FavoriteController {

    /** 收藏业务层 */
    private final FavoriteService favoriteService;

    /**
     * 收藏夹页面
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 收藏夹视图名
     */
    @GetMapping("/user/favorite")
    public String favoritePage(HttpSession session, Model model) {
        model.addAttribute("userId", currentUser(session).getId());
        return "user-favorite";
    }

    /**
     * 收藏列表接口（分页）
     *
     * @param page    页码
     * @param session 会话对象
     * @return 收藏分页结果
     */
    @GetMapping("/user/favorite/api/list")
    @ResponseBody
    public Result<PageResult<FavoriteVO>> list(@RequestParam(value = "page", defaultValue = "1") int page,
                                              HttpSession session) {
        return Result.success(favoriteService.pageByUser(currentUser(session).getId(), page, 12));
    }

    /**
     * 收藏/取消收藏切换接口
     *
     * @param params  参数（goodsId）
     * @param session 会话对象
     * @return 切换后是否已收藏
     */
    @PostMapping("/user/favorite/api/toggle")
    @ResponseBody
    public Result<Map<String, Boolean>> toggle(@RequestBody Map<String, Long> params, HttpSession session) {
        Long goodsId = params.get("goodsId");
        if (goodsId == null) {
            throw new BizException(400, "商品ID不能为空");
        }
        boolean favorited = favoriteService.toggle(currentUser(session).getId(), goodsId);
        return Result.success(Map.of("favorited", favorited));
    }

    /**
     * 收藏状态查询接口（商品详情页爱心按钮）
     *
     * @param goodsId 商品ID
     * @param session 会话对象
     * @return 是否已收藏
     */
    @GetMapping("/user/favorite/api/status")
    @ResponseBody
    public Result<Map<String, Boolean>> status(@RequestParam("goodsId") Long goodsId, HttpSession session) {
        boolean favorited = favoriteService.isFavorited(currentUser(session).getId(), goodsId);
        return Result.success(Map.of("favorited", favorited));
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 从 Session 获取当前登录用户（未登录抛 401）
     *
     * @param session 会话对象
     * @return 当前用户
     */
    private User currentUser(HttpSession session) {
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        if (user == null) {
            throw new BizException(401, "请先登录");
        }
        return user;
    }
}
