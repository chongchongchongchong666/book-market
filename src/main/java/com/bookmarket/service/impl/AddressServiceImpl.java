package com.bookmarket.service.impl;

import com.bookmarket.entity.UserAddress;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.UserAddressMapper;
import com.bookmarket.service.AddressService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 收货地址簿业务层实现类
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AddressServiceImpl implements AddressService {

    /** 单用户地址数量上限（防滥用） */
    private static final int MAX_ADDRESSES = 20;

    /** 地址 Mapper */
    private final UserAddressMapper addressMapper;

    /**
     * 查询用户全部地址
     *
     * @param userId 用户ID
     * @return 地址列表
     */
    @Override
    public List<UserAddress> listByUser(Long userId) {
        return addressMapper.selectByUserId(userId);
    }

    /**
     * 新增或更新收货地址
     *
     * @param userId  用户ID
     * @param address 地址实体
     * @return 保存后的地址
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserAddress save(Long userId, UserAddress address) {
        // 1. 字段校验
        validate(address);
        // 2. 更新本人地址（id 非空时校验归属，越权返回 404）
        if (address.getId() != null) {
            UserAddress exist = addressMapper.selectById(address.getId(), userId);
            if (exist == null) {
                throw new BizException(404, "地址不存在或无权操作");
            }
            address.setUserId(userId);
            addressMapper.update(address);
        } else {
            // 3. 新增地址：数量上限校验
            if (addressMapper.countByUser(userId) >= MAX_ADDRESSES) {
                throw new BizException(400, "最多可保存 " + MAX_ADDRESSES + " 条收货地址，请先删除不用的地址");
            }
            address.setUserId(userId);
            // 首条地址自动设为默认，方便下单直接使用
            if (address.getIsDefault() == null) {
                address.setIsDefault(addressMapper.countByUser(userId) == 0 ? 1 : 0);
            }
            addressMapper.insert(address);
        }
        // 4. 默认地址唯一性：设为默认时先清空其他默认标记
        if (Integer.valueOf(1).equals(address.getIsDefault())) {
            addressMapper.clearDefault(userId);
            addressMapper.setDefault(address.getId(), userId);
        }
        log.info("收货地址已保存：userId={}, addressId={}", userId, address.getId());
        return addressMapper.selectById(address.getId(), userId);
    }

    /**
     * 删除收货地址（仅本人）
     *
     * @param userId 用户ID
     * @param id     地址ID
     */
    @Override
    public void delete(Long userId, Long id) {
        int affected = addressMapper.deleteById(id, userId);
        if (affected == 0) {
            throw new BizException(404, "地址不存在或无权操作");
        }
    }

    /**
     * 设置默认收货地址
     *
     * @param userId 用户ID
     * @param id     地址ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setDefault(Long userId, Long id) {
        UserAddress exist = addressMapper.selectById(id, userId);
        if (exist == null) {
            throw new BizException(404, "地址不存在或无权操作");
        }
        // 先清空默认标记再设置，保证唯一默认
        addressMapper.clearDefault(userId);
        addressMapper.setDefault(id, userId);
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 地址字段校验：收货人 2~30 字 / 手机号 11 位数字 / 地址 5~200 字
     *
     * @param address 地址实体
     */
    private void validate(UserAddress address) {
        if (address.getReceiverName() == null || address.getReceiverName().trim().length() < 2
                || address.getReceiverName().trim().length() > 30) {
            throw new BizException(400, "收货人姓名须为 2~30 个字符");
        }
        String phone = address.getReceiverPhone() == null ? "" : address.getReceiverPhone().trim();
        if (!phone.matches("\\d{11}")) {
            throw new BizException(400, "联系电话须为 11 位数字");
        }
        String addr = address.getReceiverAddress() == null ? "" : address.getReceiverAddress().trim();
        if (addr.length() < 5 || addr.length() > 200) {
            throw new BizException(400, "收货地址须为 5~200 个字符");
        }
        // 归一化存储（去首尾空白）
        address.setReceiverName(address.getReceiverName().trim());
        address.setReceiverPhone(phone);
        address.setReceiverAddress(addr);
    }
}
