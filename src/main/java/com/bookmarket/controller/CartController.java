package com.bookmarket.controller;

import com.bookmarket.dto.CartMergeItemForm;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.CartService;
import com.bookmarket.util.Result;
import com.bookmarket.vo.CartItemVO;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 购物车控制器
 *
 * <p>页面路由渲染购物车视图；/cart/api/** 提供 JSON 接口支撑
 * 「加购 / 改数量 / 删除 / 勾选 / 本地合并」的局部刷新交互。
 * 全部接口从 Session 取当前用户，配合 Service 层实现数据隔离。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class CartController {

    /** 购物车业务层（构造器注入） */
    private final CartService cartService;

    /**
     * 购物车页面：服务端渲染初始列表，JS 增强局部交互
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 购物车视图名
     */
    @GetMapping("/cart")
    public String cartPage(HttpSession session, Model model) {
        User user = currentUser(session);
        model.addAttribute("cartItems", cartService.listItems(user.getId()));
        return "cart";
    }

    /**
     * 购物车数据接口（JSON）：供前端局部刷新与本地缓存同步
     *
     * @param session 会话对象
     * @return 购物车列表
     */
    @GetMapping("/cart/api/data")
    @ResponseBody
    public Result<List<CartItemVO>> cartData(HttpSession session) {
        return Result.success(cartService.listItems(currentUser(session).getId()));
    }

    /**
     * 加入购物车（重复加购自动累加数量）
     *
     * @param params  商品参数（goodsId/count）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/cart/api/add")
    @ResponseBody
    public Result<Void> add(@RequestBody Map<String, Integer> params, HttpSession session) {
        Integer goodsId = params.get("goodsId");
        Integer count = params.getOrDefault("count", 1);
        if (goodsId == null) {
            throw new BizException(400, "商品ID不能为空");
        }
        cartService.add(currentUser(session).getId(), goodsId.longValue(), count);
        return Result.success("已加入购物车");
    }

    /**
     * 修改购物车商品数量
     *
     * @param params  参数（cartItemId/count）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/cart/api/update")
    @ResponseBody
    public Result<Void> update(@RequestBody Map<String, Integer> params, HttpSession session) {
        Long cartItemId = toLong(params.get("cartItemId"));
        Integer count = params.get("count");
        cartService.updateCount(currentUser(session).getId(), cartItemId, count);
        return Result.success("数量已更新");
    }

    /**
     * 更新勾选状态（批量结算勾选）
     *
     * @param params  参数（cartItemId/checked）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/cart/api/check")
    @ResponseBody
    public Result<Void> check(@RequestBody Map<String, Object> params, HttpSession session) {
        Long cartItemId = toLong(params.get("cartItemId"));
        Boolean checked = Boolean.valueOf(String.valueOf(params.get("checked")));
        cartService.updateChecked(currentUser(session).getId(), cartItemId, checked);
        return Result.success("勾选状态已更新");
    }

    /**
     * 批量更新勾选状态（全选/取消全选）
     *
     * <p>替代前端逐条串行调用 /cart/api/check：10 件商品从 10 次往返降为 1 次。</p>
     *
     * @param params  参数（cartItemIds 列表 / checked）
     * @param session 会话对象
     * @return 统一响应（实际更新条数）
     */
    @PostMapping("/cart/api/check-batch")
    @ResponseBody
    public Result<Integer> checkBatch(@RequestBody Map<String, Object> params, HttpSession session) {
        @SuppressWarnings("unchecked")
        List<Object> rawIds = (List<Object>) params.get("cartItemIds");
        List<Long> cartItemIds = rawIds == null ? List.of() : rawIds.stream()
                .map(this::toLong)
                .filter(java.util.Objects::nonNull)
                .toList();
        Boolean checked = Boolean.valueOf(String.valueOf(params.get("checked")));
        int updated = cartService.updateCheckedBatch(currentUser(session).getId(), cartItemIds, checked);
        return Result.success("勾选状态已更新", updated);
    }

    /**
     * 删除购物车商品（支持批量）
     *
     * @param params  参数（cartItemIds 列表）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/cart/api/delete")
    @ResponseBody
    public Result<Void> delete(@RequestBody Map<String, List<Long>> params, HttpSession session) {
        cartService.delete(currentUser(session).getId(), params.get("cartItemIds"));
        return Result.success("删除成功");
    }

    /**
     * 本地购物车合并接口（登录后双向同步核心）
     *
     * <p>前端将 localStorage 暂存的购物车数据提交合并到服务端，
     * 合并成功后由前端清空本地存储。</p>
     *
     * @param localItems 本地购物车项
     * @param session    会话对象
     * @return 统一响应
     */
    @PostMapping("/cart/api/merge")
    @ResponseBody
    public Result<Void> merge(@RequestBody List<CartMergeItemForm> localItems, HttpSession session) {
        cartService.mergeLocal(currentUser(session).getId(), localItems);
        return Result.success("本地购物车已同步");
    }

    /**
     * 购物车角标数量接口（JSON）
     *
     * @param session 会话对象
     * @return 购物车记录数
     */
    @GetMapping("/cart/api/count")
    @ResponseBody
    public Result<Long> count(HttpSession session) {
        return Result.success(cartService.count(currentUser(session).getId()));
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 从 Session 获取当前登录用户（未登录抛 401 异常，由全局异常处理器统一响应）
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

    /**
     * Object 安全转 Long（兼容前端数字传参）
     *
     * @param value 原始值
     * @return Long 值
     */
    private Long toLong(Object value) {
        if (value == null) {
            throw new BizException(400, "参数缺失");
        }
        return Long.valueOf(String.valueOf(value));
    }
}
