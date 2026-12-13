package com.bookmarket.controller;

import com.bookmarket.entity.SearchHistory;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.HistoryService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import com.bookmarket.vo.BrowseHistoryVO;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Map;

/**
 * 浏览/搜索历史控制器（个人用户端）
 *
 * <p>浏览足迹与搜索足迹的查询、删除与清空；商品浏览与关键词搜索在
 * {@link HomeController} 中自动记录。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class HistoryController {

    /** 历史业务层 */
    private final HistoryService historyService;

    /**
     * 浏览历史页面（含搜索历史区）
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 浏览历史视图名
     */
    @GetMapping("/user/history")
    public String historyPage(HttpSession session, Model model) {
        model.addAttribute("userId", currentUser(session).getId());
        return "user-history";
    }

    /**
     * 浏览历史列表接口（分页）
     *
     * @param page    页码
     * @param session 会话对象
     * @return 浏览历史分页结果
     */
    @GetMapping("/user/history/api/list")
    @ResponseBody
    public Result<PageResult<BrowseHistoryVO>> list(@RequestParam(value = "page", defaultValue = "1") int page,
                                                   HttpSession session) {
        return Result.success(historyService.pageBrowse(currentUser(session).getId(), page, 12));
    }

    /**
     * 最近搜索关键词接口（搜索框快捷复用）
     *
     * @param session 会话对象
     * @return 搜索记录列表
     */
    @GetMapping("/user/history/api/searches")
    @ResponseBody
    public Result<List<SearchHistory>> searches(HttpSession session) {
        return Result.success(historyService.listSearches(currentUser(session).getId()));
    }

    /**
     * 删除单条搜索记录接口
     *
     * @param params  参数（keyword）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/user/history/api/search/delete")
    @ResponseBody
    public Result<Void> deleteSearch(@RequestBody Map<String, String> params, HttpSession session) {
        String keyword = params.get("keyword");
        if (keyword == null || keyword.isBlank()) {
            throw new BizException(400, "关键词不能为空");
        }
        historyService.deleteSearch(currentUser(session).getId(), keyword.trim());
        return Result.success(null);
    }

    /**
     * 清空浏览历史接口
     *
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/user/history/api/clear")
    @ResponseBody
    public Result<Void> clear(HttpSession session) {
        historyService.clearBrowse(currentUser(session).getId());
        return Result.success(null);
    }

    /**
     * 清空搜索历史接口
     *
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/user/history/api/clear-searches")
    @ResponseBody
    public Result<Void> clearSearches(HttpSession session) {
        historyService.clearSearches(currentUser(session).getId());
        return Result.success(null);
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
