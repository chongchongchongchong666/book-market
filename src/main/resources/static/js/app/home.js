/* ============================================================
   home.js · 首页逻辑
   职责：横幅统计数字计算 + 索引行价格格式化 + 全局组件挂载
   ============================================================ */
import { bootstrap } from './boot.js';
import { money } from './api.js';

bootstrap({
  data() {
    const d = this.$boot.pageData;
    return {
      hotGoods: d.hotGoods || [],
      newGoods: d.newGoods || [],
      categories: d.categories || [],
      /** 横幅统计：在售好书数 = 热销+最新去重估算，分类数 */
      stats: {
        books: (d.hotGoods || []).length + (d.newGoods || []).length,
        categories: (d.categories || []).length
      }
    };
  },
  methods: {
    /** 金额格式化（索引行价格列，保留 2 位小数） */
    money
  }
});
