/* ============================================================
   goods.js · 商品检索页逻辑
   职责：筛选条件管理、排序切换、分页跳转（URL 参数驱动）
   ============================================================ */
import { bootstrap } from './boot.js';
import { toast } from './store.js';

/** 成色筛选选项 */
const GRADE_OPTIONS = [
  { value: '', label: '不限' },
  { value: 'NEW', label: '全新' },
  { value: 'LIKE_NEW', label: '九成新' },
  { value: 'GOOD', label: '八成新' },
  { value: 'FAIR', label: '七成新及以下' }
];

/** 排序选项 */
const SORT_OPTIONS = [
  { value: 'default', label: '综合' },
  { value: 'sales', label: '销量优先' },
  { value: 'price_asc', label: '价格 ↑' },
  { value: 'price_desc', label: '价格 ↓' },
  { value: 'newest', label: '最新上架' }
];

bootstrap({
  data() {
    const d = this.$boot.pageData;
    return {
      param: d.param || {},          // 检索参数（keyword/categoryId/grade/price/sort/page）
      pageResult: d.pageResult || { list: [], total: 0, totalPages: 1, page: 1 },
      categories: d.categories || [],
      gradeOptions: GRADE_OPTIONS,
      sortOptions: SORT_OPTIONS,
      minDraft: d.param ? d.param.minPrice : '',   // 价格区间草稿（点确定才提交）
      maxDraft: d.param ? d.param.maxPrice : ''
    };
  },
  methods: {
    /**
     * 组装检索 URL（保留现有筛选条件，替换指定参数）
     * @param {object} patch 覆盖的参数集合
     * @returns {string} 目标 URL
     */
    buildUrl(patch) {
      const q = Object.assign({}, this.param, patch);
      const parts = [];
      if (q.keyword) parts.push('keyword=' + encodeURIComponent(q.keyword));
      if (q.categoryId) parts.push('categoryId=' + q.categoryId);
      if (q.conditionGrade) parts.push('conditionGrade=' + q.conditionGrade);
      if (q.minPrice !== undefined && q.minPrice !== null && q.minPrice !== '') parts.push('minPrice=' + q.minPrice);
      if (q.maxPrice !== undefined && q.maxPrice !== null && q.maxPrice !== '') parts.push('maxPrice=' + q.maxPrice);
      if (q.sort && q.sort !== 'default') parts.push('sort=' + q.sort);
      if (q.page && q.page > 1) parts.push('page=' + q.page);
      return '/goods/list' + (parts.length ? '?' + parts.join('&') : '');
    },

    /**
     * 切换筛选/排序并跳转
     * @param {object} patch 覆盖参数
     */
    apply(patch) {
      window.location.href = this.buildUrl(Object.assign({ page: 1 }, patch));
    },

    /**
     * 价格区间确定（含下限>上限的即时提示）
     */
    applyPrice() {
      const min = this.minDraft, max = this.maxDraft;
      if (min !== '' && max !== '' && Number(min) > Number(max)) {
        toast.show('价格区间不合法：最低价不能大于最高价', 'error');
        return;
      }
      this.apply({ minPrice: min, maxPrice: max });
    },

    /**
     * 分页跳转（滚回列表顶部）
     * @param {number} p 页码
     */
    goPage(p) {
      window.location.href = this.buildUrl({ page: p });
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }
});
