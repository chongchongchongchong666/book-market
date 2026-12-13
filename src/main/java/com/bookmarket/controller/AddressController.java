package com.bookmarket.controller;

import com.bookmarket.entity.User;
import com.bookmarket.entity.UserAddress;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.AddressService;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

/**
 * 收货地址簿控制器（个人用户端）
 *
 * <p>常用收货地址的增删改查与默认地址切换；下单时从地址簿快速选择填入收货信息。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class AddressController {

    /** 地址业务层 */
    private final AddressService addressService;

    /**
     * 收货地址管理页面
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 地址管理视图名
     */
    @GetMapping("/user/address")
    public String addressPage(HttpSession session, Model model) {
        model.addAttribute("addresses", addressService.listByUser(currentUser(session).getId()));
        return "user-address";
    }

    /**
     * 地址列表接口（下单表单「从地址簿选择」也复用）
     *
     * @param session 会话对象
     * @return 地址列表
     */
    @GetMapping("/user/address/api/list")
    @ResponseBody
    public Result<List<UserAddress>> list(HttpSession session) {
        return Result.success(addressService.listByUser(currentUser(session).getId()));
    }

    /**
     * 新增/更新地址接口
     *
     * @param address 地址实体（id 为空=新增）
     * @param session 会话对象
     * @return 保存后的地址
     */
    @PostMapping("/user/address/api/save")
    @ResponseBody
    public Result<UserAddress> save(@RequestBody UserAddress address, HttpSession session) {
        return Result.success(addressService.save(currentUser(session).getId(), address));
    }

    /**
     * 删除地址接口
     *
     * @param id      地址ID
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/user/address/api/delete/{id}")
    @ResponseBody
    public Result<Void> delete(@PathVariable("id") Long id, HttpSession session) {
        addressService.delete(currentUser(session).getId(), id);
        return Result.success(null);
    }

    /**
     * 设置默认地址接口
     *
     * @param id      地址ID
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/user/address/api/default/{id}")
    @ResponseBody
    public Result<Void> setDefault(@PathVariable("id") Long id, HttpSession session) {
        addressService.setDefault(currentUser(session).getId(), id);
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
