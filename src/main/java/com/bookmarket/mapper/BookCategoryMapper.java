package com.bookmarket.mapper;

import com.bookmarket.entity.BookCategory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 书籍分类 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface BookCategoryMapper {

    /**
     * 查询全部分类（按排序号升序）
     *
     * @return 分类列表
     */
    @Select("SELECT * FROM book_category ORDER BY sort ASC, id ASC")
    List<BookCategory> selectAll();

    /**
     * 按分类ID查询分类
     *
     * @param id 分类ID
     * @return 分类实体
     */
    @Select("SELECT * FROM book_category WHERE id = #{id}")
    BookCategory selectById(@Param("id") Long id);
}
