/* ============================================================
   cart.js · 购物车本地/服务端双向同步模块
   同步机制：
   1. 未登录加购 -> 暂存 localStorage（本地购物车）
   2. 登录成功/进购物车页 -> 自动调用 /cart/api/merge 合并到服务端
   3. 服务端为唯一事实源，合并完成后清空本地暂存
   ============================================================ */
import { api, apiGet } from './api.js';
import { toast, cartState, session } from './store.js';

/** 本地购物车存储键名 */
const LOCAL_CART_KEY = 'BOOK_MARKET_LOCAL_CART';

/**
 * 读取本地购物车
 * @returns {Array} [{goodsId, count}]
 */
export function getLocalCart() {
  try { return JSON.parse(localStorage.getItem(LOCAL_CART_KEY)) || []; }
  catch (e) { return []; }
}

/**
 * 保存本地购物车
 * @param {Array} items 购物车项
 */
export function saveLocalCart(items) {
  localStorage.setItem(LOCAL_CART_KEY, JSON.stringify(items));
}

/** 清空本地购物车（合并到服务端后调用） */
export function clearLocalCart() {
  localStorage.removeItem(LOCAL_CART_KEY);
}

/**
 * 商品暂存到本地购物车（未登录场景，重复暂存累加数量）
 * @param {number} goodsId 商品ID
 * @param {number} count   数量
 */
export function addLocalCartItem(goodsId, count) {
  const items = getLocalCart();
  const exist = items.find(it => it.goodsId === goodsId);
  if (exist) exist.count += count;
  else items.push({ goodsId, count });
  saveLocalCart(items);
  cartState.localCount = items.length;
}

/**
 * 合并本地购物车到服务端（双向同步核心）
 * @returns {Promise<boolean>} 是否发生了合并
 */
export async function mergeLocalCart() {
  const items = getLocalCart();
  if (items.length === 0) return false;
  const result = await api('/cart/api/merge', items);
  if (result.code === 200) {
    clearLocalCart();
    cartState.localCount = 0;
    toast.show('本地购物车已同步到服务端');
    return true;
  }
  return false;
}

/**
 * 加入购物车入口：已登录调服务端，未登录暂存本地
 * @param {number} goodsId 商品ID
 * @param {number} count   数量
 */
export async function addToCart(goodsId, count) {
  count = count || 1;
  // silent401：未登录时不强制跳转，静默走本地暂存（浏览不被打断）
  const result = await api('/cart/api/add', { goodsId, count }, { silent401: true });
  if (result.code === 200) {
    toast.show('已加入购物车');
    refreshCartBadge();
  } else if (result.code === 401) {
    addLocalCartItem(goodsId, count);
    toast.show('已暂存到本地购物车，登录后自动同步');
  }
}

/**
 * 刷新导航栏购物车角标
 */
export async function refreshCartBadge() {
  if (!session.loggedIn) return;
  const result = await apiGet('/cart/api/count');
  if (result.code === 200) {
    const next = result.data > 99 ? 99 : result.data;
    if (next !== cartState.count) {
      cartState.count = next;
      // 角标跳动微动画由 CSS class 驱动，组件层监听数值变化触发
    }
  }
}

/**
 * 页面初始化：登录态同步本地购物车 + 刷新角标
 * @param {boolean} loggedIn 是否登录
 */
export async function initCartSync(loggedIn) {
  session.loggedIn = loggedIn;
  if (loggedIn) {
    const merged = await mergeLocalCart();
    if (merged) {
      setTimeout(() => window.location.reload(), 700);  // 合并后刷新展示最新数据
      return;
    }
    refreshCartBadge();
  } else {
    cartState.localCount = getLocalCart().length;
  }
}
