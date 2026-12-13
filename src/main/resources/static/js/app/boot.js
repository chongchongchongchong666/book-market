/* ============================================================
   boot.js · 应用引导入口
   职责：创建 Vue 应用、注册组件、挂载、初始化交互增强
   各页面模板通过 window.APP_BOOTSTRAP 传递页面数据与配置
   ============================================================ */
import { registerComponents, CartBadge } from './components.js';
import { initCartSync } from './cart.js';
import { session, cartState } from './store.js';

/**
 * 滚动渐显已移除（no-reveal 规则：滚动触发的入场动效是模板感来源）。
 * 原 IntersectionObserver 驱动已随 .reveal 静态化一并退役，
 * 首屏入场仅保留 CSS 一次性 fade-up 编排。
 */

/**
 * 顶栏滚动阴影：页面下滚后为导航添加投影，强化层次
 */
function initNavShadow() {
  const nav = document.querySelector('.navbar');
  if (!nav) return;
  const onScroll = () => nav.classList.toggle('scrolled', window.scrollY > 8);
  window.addEventListener('scroll', onScroll, { passive: true });
  onScroll();
}

/**
 * 注册 Element Plus 组件库与图标库
 * 组件库提供 el-* 基础组件（按钮/表单/表格/分页等），图标库提供 el-icon 内可用图标
 * @param {object} app Vue 应用实例
 */
function registerElementPlus(app) {
  // 注册 Element Plus 全量组件与指令（本地 vendor 全局构建），并切换中文语言包
  if (window.ElementPlus) {
    app.use(window.ElementPlus, { locale: window.ElementPlusLocaleZhCn });
  }
  // 全局注册 Element Plus 图标组件（<el-icon><Search /></el-icon> 形式使用）
  if (window.ElementPlusIconsVue) {
    for (const [name, comp] of Object.entries(window.ElementPlusIconsVue)) {
      app.component(name, comp);
    }
  }
}

/**
 * 应用主入口：组合页面数据 -> 创建 Vue app -> 挂载 -> 初始化增强
 * @param {object} pageApp 页面级 Vue 配置（data/methods/setup）
 */
export function bootstrap(pageApp) {
  const meta = window.APP_BOOTSTRAP || { loggedIn: false, pageData: {} };
  session.loggedIn = !!meta.loggedIn;
  // 服务端注入的购物车数量初始化到全局状态（角标即时正确）
  if (meta.pageData && typeof meta.pageData.cartCount === 'number') {
    cartState.count = meta.pageData.cartCount;
  }

  const app = Vue.createApp(pageApp || { setup() { return {}; } });
  registerComponents(app);
  registerElementPlus(app);
  // 向全部组件注入启动数据（登录态 + 页面初始数据）
  app.provide('bootstrap', meta);
  app.config.globalProperties.$boot = meta;
  // 挂载失败兜底：把「静默空白」变成可操作的错误提示
  // （背景：浏览器缓存旧脚本与新模板混用时渲染会抛错，v-cloak 不解除导致整页空白）
  try {
    app.mount('#app');
  } catch (e) {
    console.error('[boot] 页面应用挂载失败：', e);
    const host = document.getElementById('app');
    if (host) {
      host.removeAttribute('v-cloak');
      host.innerHTML = '<div class="card" style="margin:60px auto;max-width:520px;text-align:center;padding:42px 36px">' +
        '<h2 style="font-family:var(--font-serif);font-size:20px;margin-bottom:10px">页面加载异常</h2>' +
        '<p style="color:var(--ink-2);font-size:14px;line-height:1.8">脚本与页面版本不一致或资源加载失败。<br>请强制刷新页面（Ctrl + F5）后重试；若仍异常，请清空浏览器缓存。</p>' +
        '<a class="btn btn-primary" style="margin-top:18px" href="javascript:location.reload(true)">重新加载</a></div>';
    }
  }

  // 顶栏购物车角标：独立迷你挂载点（角标在主应用之外的导航里）
  const badgeMount = document.getElementById('cartBadgeMount');
  if (badgeMount) {
    Vue.createApp(CartBadge).mount(badgeMount);
  }

  // 交互增强与购物车同步（保持原有双向同步逻辑）
  initCartSync(meta.loggedIn);
  initNavShadow();
}
