package com.bookmarket.mapper;

import com.bookmarket.entity.UserAddress;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 收货地址簿 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface UserAddressMapper {

    /**
     * 新增收货地址
     *
     * @param address 地址实体
     * @return 影响行数
     */
    @Insert("INSERT INTO user_address(user_id, receiver_name, receiver_phone, receiver_address, is_default) " +
            "VALUES(#{userId}, #{receiverName}, #{receiverPhone}, #{receiverAddress}, #{isDefault})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserAddress address);

    /**
     * 更新收货地址（归属校验由 Service 层保障）
     *
     * @param address 地址实体（含 id、userId）
     * @return 影响行数
     */
    @Update("UPDATE user_address SET receiver_name = #{receiverName}, receiver_phone = #{receiverPhone}, " +
            "receiver_address = #{receiverAddress}, is_default = #{isDefault}, update_time = CURRENT_TIMESTAMP " +
            "WHERE id = #{id} AND user_id = #{userId}")
    int update(UserAddress address);

    /**
     * 删除收货地址（仅本人，SQL 层数据隔离）
     *
     * @param id     地址ID
     * @param userId 归属用户ID
     * @return 影响行数
     */
    @Delete("DELETE FROM user_address WHERE id = #{id} AND user_id = #{userId}")
    int deleteById(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 查询用户的全部地址（默认地址排最前，其余按创建时间倒序）
     *
     * @param userId 用户ID
     * @return 地址列表
     */
    @Select("SELECT * FROM user_address WHERE user_id = #{userId} ORDER BY is_default DESC, create_time DESC")
    List<UserAddress> selectByUserId(@Param("userId") Long userId);

    /**
     * 按地址ID查询（校验归属用户）
     *
     * @param id     地址ID
     * @param userId 归属用户ID
     * @return 地址（不存在或越权返回 null）
     */
    @Select("SELECT * FROM user_address WHERE id = #{id} AND user_id = #{userId}")
    UserAddress selectById(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 清空用户的全部默认标记（设置新默认前调用，保证唯一默认）
     *
     * @param userId 用户ID
     * @return 影响行数
     */
    @Update("UPDATE user_address SET is_default = 0, update_time = CURRENT_TIMESTAMP WHERE user_id = #{userId}")
    int clearDefault(@Param("userId") Long userId);

    /**
     * 设置默认地址
     *
     * @param id     地址ID
     * @param userId 归属用户ID
     * @return 影响行数
     */
    @Update("UPDATE user_address SET is_default = 1, update_time = CURRENT_TIMESTAMP WHERE id = #{id} AND user_id = #{userId}")
    int setDefault(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 统计用户地址数量（个人中心概览）
     *
     * @param userId 用户ID
     * @return 地址数量
     */
    @Select("SELECT COUNT(*) FROM user_address WHERE user_id = #{userId}")
    long countByUser(@Param("userId") Long userId);
}
