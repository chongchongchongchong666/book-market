/* ============================================================
   api.js · 统一请求层与工具函数
   职责：HTTP 请求封装、超时控制、统一错误提示、金额格式化、表单校验
   ============================================================ */
import { toast } from './store.js';

/** 统一请求超时时间（毫秒）：弱网下防止请求悬挂导致连点重复提交 */
const REQUEST_TIMEOUT = 20000;

/**
 * 构建带超时控制的 fetch 选项（AbortController 实现）
 * @param {object} options 基础 fetch 选项
 * @returns {{options: object, controller: AbortController|null}} 选项与控制器
 */
function withTimeout(options) {
  if (typeof AbortController === 'undefined') {
    return { options, controller: null };
  }
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT);
  // 请求完成后清理定时器，避免常驻开销
  options.signal = controller.signal;
  options._clearTimer = () => clearTimeout(timer);
  return { options, controller };
}

/**
 * 统一 POST JSON 请求（完整异常捕获 + 超时控制）
 * @param {string} url     接口地址
 * @param {object} data    请求体
 * @param {object} [opts]  可选项：silent401=true 时 401 不提示不跳转（由调用方自行处理）
 * @returns {Promise<object>} 后端 Result {code,message,data}
 */
export async function api(url, data, opts) {
  const { options } = withTimeout({
    method: 'POST',
    headers: { 'Content-Type': 'application/json;charset=UTF-8', 'X-Requested-With': 'XMLHttpRequest' },
    body: JSON.stringify(data || {})
  });
  try {
    const resp = await fetch(url, options);
    if (!resp.ok) {
      toast.show('请求失败（HTTP ' + resp.status + '），请稍后重试', 'error');
      return { code: resp.status, message: 'HTTP 错误', data: null };
    }
    const result = await resp.json();
    if (result.code === 401) {
      // 静默模式：交由调用方处理 401（如加购暂存本地场景）
      if (!(opts && opts.silent401)) {
        toast.show('请先登录后再操作', 'error');
        setTimeout(() => { window.location.href = '/login'; }, 900);
      }
    } else if (result.code !== 200) {
      toast.show(result.message || '操作失败', 'error');
    }
    return result;
  } catch (e) {
    // 超时中断与网络异常分流提示，信息更可定位
    const timeout = e && e.name === 'AbortError';
    console.error(timeout ? '请求超时：' : '请求异常：', e);
    toast.show(timeout ? '请求超时，请检查网络后重试' : '网络异常，请检查网络后重试', 'error');
    return { code: -1, message: timeout ? '请求超时' : '网络异常', data: null };
  } finally {
    if (options._clearTimer) options._clearTimer();
  }
}

/**
 * 统一 GET JSON 请求（超时控制 + 401 与 POST 行为对齐）
 * @param {string} url 接口地址
 * @returns {Promise<object>} 后端 Result
 */
export async function apiGet(url) {
  const { options } = withTimeout({ headers: { 'X-Requested-With': 'XMLHttpRequest' } });
  try {
    const resp = await fetch(url, options);
    if (!resp.ok) {
      toast.show('请求失败（HTTP ' + resp.status + '）', 'error');
      return { code: resp.status, data: null };
    }
    const result = await resp.json();
    // 401 未登录：与 POST 行为对齐（提示并跳转登录页，避免页面数据静默缺失）
    if (result.code === 401) {
      toast.show('请先登录后再操作', 'error');
      setTimeout(() => { window.location.href = '/login'; }, 900);
    }
    return result;
  } catch (e) {
    const timeout = e && e.name === 'AbortError';
    console.error(timeout ? '请求超时：' : '请求异常：', e);
    toast.show(timeout ? '请求超时，请检查网络后重试' : '网络异常，请检查网络后重试', 'error');
    return { code: -1, data: null };
  } finally {
    if (options._clearTimer) options._clearTimer();
  }
}

/**
 * 上传文件（FormData）
 * @param {string} url  上传地址
 * @param {File}   file 文件对象
 * @returns {Promise<object>} 后端 Result
 */
export async function uploadFile(url, file) {
  const formData = new FormData();
  formData.append('file', file);
  try {
    const resp = await fetch(url, {
      method: 'POST',
      headers: { 'X-Requested-With': 'XMLHttpRequest' },
      body: formData
    });
    return await resp.json();
  } catch (e) {
    toast.show('网络异常，上传失败', 'error');
    return { code: -1, data: null };
  }
}

/**
 * 带上传进度的文件上传（XHR 实现，fetch 无上传进度事件）
 * @param {string}   url        上传地址
 * @param {FormData} formData   表单数据
 * @param {function} onProgress 进度回调 onProgress(loadedBytes, totalBytes)
 * @returns {Promise<object>} 后端 Result
 */
export function uploadWithProgress(url, formData, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', url);
    xhr.setRequestHeader('X-Requested-With', 'XMLHttpRequest');
    // 上传进度事件（驱动进度条百分比）
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable && typeof onProgress === 'function') {
        onProgress(e.loaded, e.total);
      }
    };
    xhr.onload = () => {
      if (xhr.status >= 200 && xhr.status < 300) {
        try {
          resolve(JSON.parse(xhr.responseText));
        } catch (e) {
          reject(new Error('响应解析失败'));
        }
      } else {
        reject(new Error('HTTP ' + xhr.status));
      }
    };
    xhr.onerror = () => reject(new Error('网络异常'));
    xhr.send(formData);
  });
}

/**
 * 金额格式化（保留两位小数）
 * @param {number} amount 金额
 * @returns {string}
 */
export function money(amount) {
  return Number(amount || 0).toFixed(2);
}

/**
 * 商品表单前端校验（与后端 GoodsForm 注解规则一一对应）
 * @param {object} form 表单数据
 * @returns {string|null} 错误信息（null=通过）
 */
export function validateGoodsForm(form) {
  if (!form.name || form.name.trim().length < 2 || form.name.trim().length > 50) return '商品名称长度须在 2~50 个字符之间';
  if (!form.author || form.author.trim().length < 2 || form.author.trim().length > 30) return '作者长度须在 2~30 个字符之间';
  if (!form.publisher || form.publisher.trim().length < 2 || form.publisher.trim().length > 50) return '出版社长度须在 2~50 个字符之间';
  const price = Number(form.price);
  if (!form.price || isNaN(price) || price <= 0 || price > 99999) return '价格必须大于 0 且不超过 99999 元';
  if (!form.conditionGrade) return '请选择成色等级';
  if (!form.conditionDesc || form.conditionDesc.trim().length < 5 || form.conditionDesc.trim().length > 200) return '成色描述长度须在 5~200 个字符之间（说明划线/笔记/破损情况）';
  if (!form.coverImage) return '请上传或填写封面图片';
  if (!form.categoryId) return '请选择书籍分类';
  const stock = Number(form.stock);
  if (form.stock === '' || isNaN(stock) || stock < 0 || stock > 9999) return '库存必须在 0~9999 之间';
  if (form.tags && form.tags.length > 200) return '商品标签不能超过 200 个字符';
  if (form.saleRule && form.saleRule.length > 200) return '销售规则不能超过 200 个字符';
  return null;
}
