package com.bookmarket.service;

import com.bookmarket.entity.EbookFile;
import com.bookmarket.entity.User;
import org.springframework.web.multipart.MultipartFile;

/**
 * 电子书/预览文档业务层接口（图书预览功能）
 *
 * <p>支持 PDF / TXT 文档的登记、上传更换与查询，
 * 预览渲染由前端 PDF.js 完成（文件经静态资源映射直接加载）。</p>
 *
 * @author book-market
 */
public interface EbookService {

    /**
     * 按商品ID查询预览文档资源
     *
     * @param goodsId 商品ID
     * @return 预览文档（不存在返回 null）
     */
    EbookFile getByGoodsId(Long goodsId);

    /**
     * 上传/更换商品的预览文档（商家后台）
     *
     * <p>业务规则：文件类型白名单（PDF/TXT）；大小限制 20MB；
     * 同一商品仅保留一份文档（已存在则替换）；操作留痕。</p>
     *
     * @param goodsId  商品ID
     * @param file     上传文件
     * @param operator 操作人
     * @return 预览文档资源
     */
    EbookFile upload(Long goodsId, MultipartFile file, User operator);
}
