/* ============================================================
   store.js · 全局响应式状态（Vue reactive）
   职责：Toast 提示队列、购物车角标、登录态标记
   ============================================================ */
const { reactive } = Vue;

/**
 * 全局 Toast 状态与操作方法
 * 组件/页面统一调用 toast.show(msg, type)
 */
export const toast = reactive({
  list: [],
  /**
   * 弹出一条提示（2.6 秒后自动移除，带滑出动画）
   * @param {string} message 提示内容
   * @param {string} type    success / error
   */
  show(message, type) {
    const id = Date.now() + Math.random();
    this.list.push({ id, message, type: type || 'success', leaving: false });
    setTimeout(() => {
      const item = this.list.find(t => t.id === id);
      if (item) item.leaving = true;              // 标记滑出
      setTimeout(() => {
        this.list = this.list.filter(t => t.id !== id);
      }, 300);
    }, 2600);
  }
});

/**
 * 全局购物车状态（角标数量）
 */
export const cartState = reactive({
  count: 0,
  /** 本地暂存数量（未登录时展示） */
  localCount: 0,
  /** 角标显示值：已登录显示服务端数量，未登录显示本地暂存数 */
  get display() {
    return this.count > 0 ? this.count : this.localCount;
  }
});

/**
 * 登录态（由页面模板通过 window.APP_BOOTSTRAP 注入）
 */
export const session = reactive({
  loggedIn: false
});
