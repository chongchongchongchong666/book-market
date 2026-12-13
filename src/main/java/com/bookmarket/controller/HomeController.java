package com.bookmarket.controller;

import com.bookmarket.dto.GoodsSearchParam;
import com.bookmarket.entity.BookCategory;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.User;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.BookCategoryFacade;
import com.bookmarket.service.GoodsService;
import com.bookmarket.service.HistoryService;
import com.bookmarket.util.PageResult;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

/**
 * 首页与商品展示控制器
 *
 * <p>负责门户首页、商品检索列表页、商品详情页的视图渲染。
 * 检索支持：关键字 / 分类 / 成色等级 / 价格区间 / 排序 / 分页。</p>
 *
 * @author book-market
 */
@Controller
@RequestMapping
@RequiredArgsConstructor
public class HomeController {

    /** 商品业务层（构造器注入） */
    private final GoodsService goodsService;

    /** 分类业务门面（构造器注入） */
    private final BookCategoryFacade categoryFacade;

    /** 电子书业务层（预览文档入口） */
    private final com.bookmarket.service.EbookService ebookService;

    /** 浏览/搜索历史业务层（个人用户端足迹自动记录） */
    private final HistoryService historyService;

    /**
     * 门户首页：分类导航 + 热销推荐 + 最新上架
     *
     * @param model 视图模型
     * @return 首页视图名
     */
    @GetMapping("/")
    public String index(Model model) {
        // 热销推荐：按销量排序取前 8
        GoodsSearchParam hotParam = new GoodsSearchParam();
        hotParam.setSort("sales");
        hotParam.setPageSize(8);
        model.addAttribute("hotGoods", goodsService.search(hotParam).getList());
        // 最新上架：按入库时间排序取前 8
        GoodsSearchParam newParam = new GoodsSearchParam();
        newParam.setSort("newest");
        newParam.setPageSize(8);
        model.addAttribute("newGoods", goodsService.search(newParam).getList());
        // 分类导航
        model.addAttribute("categories", categoryFacade.listAll());
        return "index";
    }

    /**
     * 商品检索列表页：多条件筛选 + 排序 + 分页
     *
     * @param param 检索参数（关键字/分类/成色/价格区间/排序/页码）
     * @param model 视图模型
     * @return 列表视图名
     */
    @GetMapping("/goods/list")
    public String list(GoodsSearchParam param, Model model, HttpSession session) {
        PageResult<BookGoods> pageResult = goodsService.search(param);
        model.addAttribute("pageResult", pageResult);
        model.addAttribute("param", param);
        model.addAttribute("categories", categoryFacade.listAll());
        // 登录用户自动记录搜索足迹（个人用户端搜索历史，空关键词不记录）
        if (param.getKeyword() != null && !param.getKeyword().isBlank()) {
            User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
            if (user != null) {
                historyService.recordSearch(user.getId(), param.getKeyword());
            }
        }
        return "goods-list";
    }

    /**
     * 商品详情页
     *
     * @param id    商品ID
     * @param model 视图模型
     * @return 详情视图名
     */
    @GetMapping("/goods/{id}")
    public String detail(@PathVariable("id") Long id, Model model, HttpSession session) {
        BookGoods goods = goodsService.getDetail(id);
        model.addAttribute("goods", goods);
        // 预览文档资源（存在则详情页展示「立即预览」入口）
        model.addAttribute("ebook", ebookService.getByGoodsId(id));
        // 登录用户自动记录浏览足迹（个人用户端浏览历史）
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        if (user != null) {
            historyService.recordBrowse(user.getId(), id);
        }
        return "goods-detail";
    }

    /**
     * 友好错误页（全局异常处理器对页面型请求统一跳转至此）
     *
     * @return 错误页视图名
     */
    @GetMapping("/error-page")
    public String errorPage() {
        return "error";
    }
}
