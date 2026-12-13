/* ============================================================
   auth.js · 登录 / 注册页逻辑
   职责：表单校验（与后端规则对应）、登录（触发本地购物车合并）、注册
   ============================================================ */
import { bootstrap } from './boot.js';
import { api } from './api.js';
import { toast } from './store.js';
import { mergeLocalCart } from './cart.js';

bootstrap({
  data() {
    return {
      mode: this.$boot.pageData.mode || 'login',   // login / register
      form: { username: '', nickname: '', password: '', confirmPassword: '' },
      errors: {},                                    // 字段级错误提示
      submitting: false                              // 提交中标志（防重复提交）
    };
  },
  methods: {
    /**
     * 字段校验并记录错误
     * @param {string} field 字段名
     * @param {string} msg   错误信息（空串=通过）
     * @returns {boolean} 是否通过
     */
    setErr(field, msg) {
      this.errors[field] = msg;
      return !msg;
    },

    /**
     * 登录表单校验
     * @returns {boolean} 是否通过
     */
    validateLogin() {
      let ok = this.setErr('username', this.form.username.trim() ? '' : '请输入账号');
      ok = this.setErr('password', this.form.password ? '' : '请输入密码') && ok;
      return ok;
    },

    /**
     * 注册表单校验（与后端 RegisterForm 注解一一对应）
     * @returns {boolean} 是否通过
     */
    validateRegister() {
      let ok = this.setErr('username', /^[a-zA-Z0-9_]{4,20}$/.test(this.form.username.trim()) ? '' : '账号须为 4~20 位字母、数字或下划线');
      const nickname = this.form.nickname.trim();
      ok = this.setErr('nickname', (nickname.length >= 2 && nickname.length <= 15) ? '' : '昵称长度须在 2~15 个字符之间') && ok;
      ok = this.setErr('password', (this.form.password.length >= 6 && this.form.password.length <= 20) ? '' : '密码长度须在 6~20 位之间') && ok;
      ok = this.setErr('confirmPassword', (this.form.confirmPassword === this.form.password) ? '' : '两次输入的密码不一致') && ok;
      return ok;
    },

    /**
     * 执行登录：校验 -> 接口 -> 合并本地购物车 -> 跳首页
     * 提交中防连点：请求未返回前忽略重复触发（按钮/回车共用守卫）
     */
    async doLogin() {
      if (this.submitting || !this.validateLogin()) return;
      this.submitting = true;
      const result = await api('/auth/login', {
        username: this.form.username.trim(),
        password: this.form.password
      });
      if (result.code === 200) {
        toast.show('登录成功，正在同步本地购物车…');
        await mergeLocalCart();           // 双向同步：登录即合并本地购物车
        setTimeout(() => { window.location.href = '/'; }, 600);
        return;                          // 成功后保持提交中（即将跳转，禁止再提交）
      }
      this.submitting = false;           // 失败恢复可提交
    },

    /**
     * 执行注册：校验 -> 接口 -> 引导登录
     * 提交中防连点：请求未返回前忽略重复触发
     */
    async doRegister() {
      if (this.submitting || !this.validateRegister()) return;
      this.submitting = true;
      const result = await api('/auth/register', {
        username: this.form.username.trim(),
        nickname: this.form.nickname.trim(),
        password: this.form.password
      });
      if (result.code === 200) {
        toast.show('注册成功，请登录');
        setTimeout(() => { window.location.href = '/login'; }, 800);
        return;                          // 成功后保持提交中（即将跳转，禁止再提交）
      }
      this.submitting = false;           // 失败恢复可提交
    },

    /**
     * 提交入口（按模式分发）
     */
    submit() {
      this.mode === 'login' ? this.doLogin() : this.doRegister();
    }
  },
  mounted() {
    // 回车快捷提交
    window.addEventListener('keydown', e => {
      if (e.key === 'Enter') this.submit();
    });
  }
});
