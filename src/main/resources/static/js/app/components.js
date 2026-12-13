/* ============================================================
   components.js · Vue3 全局组件库
   组件清单：
   - goods-card     商品卡片（hover 浮起 + 快速加购）
   - qty-stepper    数量步进器（边界钳制）
   - pager          分页器（页码计算 + 省略号）
   - toast-host     全局 Toast 容器（滑入滑出）
   - empty-tip      空态占位
   - grade-tag      成色标签（等级配色）
   ============================================================ */
import { money } from './api.js';
import { toast, cartState } from './store.js';
import { addToCart } from './cart.js';

/* ---------- 成色等级配色映射（Element Plus el-tag 类型） ---------- */
const GRADE_META = {
  NEW: { name: '全新', type: 'success' },
  LIKE_NEW: { name: '九成新', type: 'warning' },
  GOOD: { name: '八成新', type: 'primary' },
  FAIR: { name: '七成新及以下', type: 'info' }
};

/**
 * 成色标签组件：按等级渲染 Element Plus el-tag（语义化配色）
 */
const GradeTag = {
  name: 'GradeTag',
  props: { grade: { type: String, default: '' }, plainName: { type: String, default: '' } },
  computed: {
    meta() { return GRADE_META[this.grade] || { name: this.plainName || this.grade, type: 'info' }; }
  },
  template: `<el-tag :type="meta.type" size="small" effect="light">{{ meta.name }}</el-tag>`
};

/**
 * 商品卡片组件：封面 + 书名 + 元信息 + 价格 + 快速加购
 * 微交互：hover 卡片浮起、封面轻微放大、加购按钮浮现
 */
const GoodsCard = {
  name: 'GoodsCard',
  components: { GradeTag },
  props: { goods: { type: Object, required: true } },
  methods: {
    money,
    /**
     * 快速加购（阻止冒泡，避免跳转详情）
     * @param {Event} e 点击事件
     */
    async quickAdd(e) {
      e.preventDefault();
      e.stopPropagation();
      await addToCart(this.goods.id, 1);
    }
  },
  template: `
    <div class="goods-card">
      <div class="goods-cover-wrap">
        <a :href="'/goods/' + goods.id">
          <img class="goods-cover" :src="goods.coverImage" :alt="goods.name"
               width="300" height="400" loading="lazy">
        </a>
        <button class="quick-add" title="快速加购" @click="quickAdd">＋</button>
      </div>
      <div class="goods-body">
        <div class="goods-name"><a :href="'/goods/' + goods.id">{{ goods.name }}</a></div>
        <div class="goods-meta">
          <span>{{ goods.author }}</span>
          <grade-tag :grade="goods.conditionGrade"></grade-tag>
        </div>
        <div class="goods-price-row">
          <span class="goods-price"><span class="unit">¥</span>{{ money(goods.price) }}</span>
          <span style="margin-left:auto;color:var(--ink-3);font-size:11.5px">已售 {{ goods.sales }}</span>
        </div>
      </div>
    </div>`
};

/**
 * 数量步进器组件：基于 Element Plus el-input-number（自动边界钳制 min ~ max）
 */
const QtyStepper = {
  name: 'QtyStepper',
  props: {
    modelValue: { type: Number, default: 1 },
    min: { type: Number, default: 1 },
    max: { type: Number, default: 9999 }
  },
  emits: ['update:modelValue', 'change'],
  methods: {
    /**
     * 数量变更：透传新值给父组件（钳制由 el-input-number 内建）
     * @param {number} val 变更后的数量
     */
    onChange(val) {
      this.$emit('update:modelValue', val);
      this.$emit('change', val);
    }
  },
  template: `
    <el-input-number :model-value="modelValue" :min="min" :max="max" size="small"
                     controls-position="right"
                     @update:model-value="onChange"></el-input-number>`
};

/**
 * 分页器组件：基于 Element Plus el-pagination（页码折叠由组件内建）
 */
const Pager = {
  name: 'Pager',
  props: {
    page: { type: Number, default: 1 },
    totalPages: { type: Number, default: 1 }
  },
  emits: ['change'],
  methods: {
    /**
     * 跳转指定页（边界保护）
     * @param {number} p 目标页
     */
    go(p) {
      const val = Math.min(this.totalPages, Math.max(1, p));
      if (val !== this.page) this.$emit('change', val);
    }
  },
  template: `
    <div class="pagination" v-if="totalPages > 1">
      <el-pagination :current-page="page" :page-size="1" :total="totalPages"
                     :pager-count="7" layout="prev, pager, next"
                     background @current-change="go"></el-pagination>
    </div>`
};

/**
 * 全局 Toast 容器组件：渲染 store 中的提示队列
 */
const ToastHost = {
  name: 'ToastHost',
  data() {
    return { toast };
  },
  template: `
    <div class="toast-wrap">
      <transition-group name="toast">
        <div v-for="t in toast.list" :key="t.id"
             class="toast" :class="{ error: t.type === 'error' }">
          <span>{{ t.type === 'error' ? '✕' : '✓' }}</span>
          <span>{{ t.message }}</span>
        </div>
      </transition-group>
    </div>`
};

/**
 * 空态占位组件
 */
const EmptyTip = {
  name: 'EmptyTip',
  // icon 参数保留兼容旧调用，但不再渲染 emoji（机械图标是 AI tell）；
  // 空态改为「发丝线 + 一句事实」的账簿式排版
  props: { icon: { type: String, default: '' }, text: { type: String, default: '暂无数据' } },
  template: `<div class="empty-tip"><span class="empty-rule"></span><p class="empty-text">{{ text }}</p></div>`
};

/**
 * 状态 pill 三态组件（Ink Controls：on 墨底反白 / in 浅底 / out 描边）
 * 统一订单、退货、导入、上下架等全部业务状态的视觉语言：
 * - pill--on：待用户动作（待支付/待审核/待上架/上传中）
 * - pill--in：进行中或正常态（待收货/已上架/已退款/已完成）
 * - pill--out：终止或异常（已取消/已驳回/失败/已下架）
 * 用法：<status-pill :status="'PAID'"></status-pill>，text 属性可覆盖文案
 */
const StatusPill = {
  name: 'StatusPill',
  props: {
    status: { type: [String, Number], default: '' },  // 状态码
    text: { type: String, default: '' }               // 文案覆盖（缺省按状态码映射）
  },
  computed: {
    /** 状态码 -> 三态样式类 */
    pillClass() {
      const s = String(this.status || '').toUpperCase();
      // 待用户动作：墨底反白强提示
      const ON = ['SUBMITTED', 'PENDING', 'PARSED', 'UPLOADING', 'PARSING'];
      // 进行中/正常态：浅底弱提示
      const IN = ['PAID', 'COMPLETED', 'LISTED', 'REFUNDED', 'REPLIED'];
      if (ON.includes(s)) return 'pill pill--on';
      if (IN.includes(s)) return 'pill pill--in';
      return 'pill pill--out';
    },
    /** 状态码 -> 中文文案（text 传入时优先） */
    label() {
      if (this.text) return this.text;
      const map = {
        SUBMITTED: '待支付', PAID: '待收货', COMPLETED: '已完成',
        CANCELLED: '已取消', RETURNED: '已退货', PENDING: '待审核',
        REFUNDED: '已退款', REJECTED: '已驳回', UPLOADING: '上传中',
        PARSING: '解析中', PARSED: '待上架', LISTED: '已上架',
        FAILED: '失败', OFF: '已下架'
      };
      return map[String(this.status || '').toUpperCase()] || String(this.status || '');
    }
  },
  template: `<span :class="pillClass">{{ label }}</span>`
};

/**
 * 购物车角标组件（带跳动微动画）
 */
const CartBadge = {
  name: 'CartBadge',
  data() {
    return { cartState, bump: false };
  },
  computed: {
    /** 角标数字（超过 99 显示 99+） */
    text() {
      const n = this.cartState.count > 0 ? this.cartState.count : this.cartState.localCount;
      return n > 99 ? '99+' : n;
    },
    /** 是否显示 */
    visible() {
      return (this.cartState.count > 0 || this.cartState.localCount > 0);
    }
  },
  watch: {
    /** 数量变化时触发跳动微动画 */
    'cartState.count'() {
      this.bump = true;
      setTimeout(() => { this.bump = false; }, 500);
    }
  },
  template: `<span class="cart-badge" v-show="visible" :class="{ bump: bump }">{{ text }}</span>`
};

/**
 * 注册全部全局组件
 * @param {object} app Vue 应用实例
 */
export function registerComponents(app) {
  app.component('goods-card', GoodsCard);
  app.component('qty-stepper', QtyStepper);
  app.component('pager', Pager);
  app.component('toast-host', ToastHost);
  app.component('empty-tip', EmptyTip);
  app.component('status-pill', StatusPill);
  app.component('grade-tag', GradeTag);
  app.component('cart-badge', CartBadge);
}

/* 导出角标组件（顶栏迷你挂载点使用） */
export { CartBadge };
