package com.bookmarket.mapper;

import com.bookmarket.entity.EbookFile;
import org.apache.ibatis.annotations.*;

/**
 * 电子书资源 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface EbookFileMapper {

    /**
     * 按商品ID查询电子书资源
     *
     * @param goodsId 商品ID
     * @return 电子书资源（不存在返回 null）
     */
    @Select("SELECT * FROM ebook_file WHERE goods_id = #{goodsId}")
    EbookFile selectByGoodsId(@Param("goodsId") Long goodsId);

    /**
     * 新增电子书资源
     *
     * @param ebook 电子书资源
     * @return 影响行数
     */
    @Insert("INSERT INTO ebook_file(goods_id, file_name, file_path, file_type, file_size) " +
            "VALUES(#{goodsId}, #{fileName}, #{filePath}, #{fileType}, #{fileSize})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(EbookFile ebook);

    /**
     * 更新电子书资源（更换文件）
     *
     * @param ebook 电子书资源
     * @return 影响行数
     */
    @Update("UPDATE ebook_file SET file_name = #{fileName}, file_path = #{filePath}, " +
            "file_type = #{fileType}, file_size = #{fileSize} WHERE goods_id = #{goodsId}")
    int update(EbookFile ebook);

    /**
     * 删除商品的电子书资源
     *
     * @param goodsId 商品ID
     * @return 影响行数
     */
    @Delete("DELETE FROM ebook_file WHERE goods_id = #{goodsId}")
    int deleteByGoodsId(@Param("goodsId") Long goodsId);
}
