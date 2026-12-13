package com.bookmarket.service;

import com.bookmarket.entity.UserAddress;

import java.util.List;

/**
 * 收货地址簿业务层接口
 *
 * <p>个人用户端常用收货地址维护：增删改查、默认地址切换；
 * 下单时可从地址簿快速选择填入收货信息。</p>
 *
 * @author book-market
 */
public interface AddressService {

    /**
     * 查询用户全部地址（默认地址排最前）
     *
     * @param userId 用户ID
     * @return 地址列表
     */
    List<UserAddress> listByUser(Long userId);

    /**
     * 新增或更新收货地址
     *
     * <p>业务规则：字段校验（收货人 2~30 字、手机号 11 位、地址 5~200 字）；
     * 每用户最多 20 条；设为默认时自动取消其他默认标记；首条地址自动成为默认。</p>
     *
     * @param userId  用户ID
     * @param address 地址实体（id 为空=新增，非空=更新本人地址）
     * @return 保存后的地址
     */
    UserAddress save(Long userId, UserAddress address);

    /**
     * 删除收货地址（仅本人）
     *
     * @param userId 用户ID
     * @param id     地址ID
     */
    void delete(Long userId, Long id);

    /**
     * 设置默认收货地址（仅本人）
     *
     * @param userId 用户ID
     * @param id     地址ID
     */
    void setDefault(Long userId, Long id);
}
