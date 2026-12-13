/* ============================================================
   detail.js · 商品详情页逻辑
   职责：数量选择、加入购物车、立即购买（含未登录本地暂存）
   ============================================================ */
import { bootstrap } from './boot.js';
import { addToCart, addLocalCartItem } from './cart.js';
import { api, apiGet, money } from './api.js';
import { toast } from './store.js';

bootstrap({
  data() {
    return {
      goods: this.$boot.pageData.goods || {},   // 商品详情（服务端注入）
      ebook: this.$boot.pageData.ebook || null, // 预览文档资源（「立即预览」入口）
      count: 1,                                  // 购买数量
      /* ==================== 书评模块状态 ==================== */
      reviewStats: { avgRating: 0, count: 0 },   // 评分统计（平均分 + 总数）
      reviews: [],                               // 书评列表
      reviewPage: 1,                             // 书评分页游标
      reviewFinished: false,                     // 书评是否已加载完
      myReviewed: false,                         // 当前用户是否已评价
      reviewForm: { rating: 5, content: '' },    // 评价表单（默认 5 星）
      reviewSending: false,                      // 提交中防重复
      /* ==================== 收藏夹状态 ==================== */
      favorited: false,                          // 当前商品是否已收藏
      favLoading: false                          // 收藏切换防连点
    };
  },
  mounted() {
    // 登录用户查询收藏状态（详情页爱心按钮初始值）
    if (this.$boot.loggedIn && this.goods.id) {
      apiGet('/user/favorite/api/status?goodsId=' + this.goods.id)
        .then((res) => {
          if (res.code === 200 && res.data) {
            this.favorited = res.data.favorited;
          }
        })
        .catch(() => { /* 静默失败，按钮保持未收藏态 */ });
    }
    // 首屏加载书评数据
    this.loadReviews();
  },
  methods: {
    money,

    /**
     * 收藏/取消收藏切换（登录用户；未登录引导登录）
     */
    async toggleFavorite() {
      if (!this.$boot.loggedIn) {
        toast.show('请先登录后再收藏', 'error');
        window.location.href = '/login?msg=' + encodeURIComponent('请先登录');
        return;
      }
      this.favLoading = true;
      const result = await api('/user/favorite/api/toggle', { goodsId: this.goods.id });
      this.favLoading = false;
      if (result.code === 200) {
        this.favorited = result.data.favorited;
        toast.show(this.favorited ? '已加入收藏夹' : '已取消收藏');
      }
    },

    /**
     * 数量变更（步进器边界由组件钳制）
     * @param {number} val 新数量
     */
    onCountChange(val) {
      this.count = val;
    },

    /**
     * 加入购物车（已登录走服务端，未登录暂存本地）
     */
    async addCart() {
      await addToCart(this.goods.id, this.count);
    },

    /**
     * 立即购买：加购后跳购物车结算（未登录引导登录）
     */
    async buyNow() {
      const result = await api('/cart/api/add', { goodsId: this.goods.id, count: this.count }, { silent401: true });
      if (result.code === 200) {
        window.location.href = '/cart';
      } else if (result.code === 401) {
        // 未登录：暂存本地并引导登录（保持双向同步语义）
        addLocalCartItem(this.goods.id, this.count);
        toast.show('请先登录后完成购买');
        setTimeout(() => { window.location.href = '/login'; }, 900);
      }
    },

    /* ==================== 书评模块方法 ==================== */

    /**
     * 加载书评数据：评分统计 + 首页书评 + 我的评价状态
     */
    async loadReviews() {
      const [stats, list, mine] = await Promise.all([
        apiGet('/review/api/stats?goodsId=' + this.goods.id),
        apiGet('/review/api/list?goodsId=' + this.goods.id + '&page=1'),
        apiGet('/review/api/has-reviewed?goodsId=' + this.goods.id)
      ]);
      if (stats.code === 200) this.reviewStats = stats.data;
      if (list.code === 200) {
        this.reviews = list.data.list;
        this.reviewFinished = list.data.list.length >= list.data.total;
      }
      if (mine.code === 200) this.myReviewed = mine.data.reviewed;
    },

    /**
     * 设置评分星级（1~5）
     * @param {number} star 星级
     */
    setRating(star) {
      this.reviewForm.rating = star;
    },

    /**
     * 发表书评：前端校验 -> 服务端（防重复）-> 局部刷新列表
     */
    async submitReview() {
      const content = (this.reviewForm.content || '').trim();
      // 前端内容校验（与后端 @Size 规则对应）
      if (content.length < 5 || content.length > 500) {
        toast.show('评价内容长度须在 5~500 个字符之间', 'error');
        return;
      }
      this.reviewSending = true;
      try {
        const result = await api('/review/add', {
          goodsId: this.goods.id,
          rating: this.reviewForm.rating,
          content: content
        }, { silent401: true });
        if (result.code === 200) {
          toast.show('评价成功，感谢您的分享');
          this.reviewForm = { rating: 5, content: '' };
          this.myReviewed = true;
          await this.loadReviews();   // 刷新统计与列表
        } else if (result.code === 401) {
          toast.show('请先登录后再评价');
          setTimeout(() => { window.location.href = '/login'; }, 900);
        }
      } finally {
        this.reviewSending = false;
      }
    },

    /**
     * 加载更多书评（分页追加）
     */
    async loadMoreReviews() {
      const result = await apiGet('/review/api/list?goodsId=' + this.goods.id + '&page=' + (this.reviewPage + 1));
      if (result.code !== 200) return;
      if (result.data.list.length === 0) {
        this.reviewFinished = true;
        return;
      }
      this.reviewPage++;
      this.reviews = this.reviews.concat(result.data.list);
      this.reviewFinished = this.reviews.length >= result.data.total;
    },

    /**
     * 星级文本（用于列表展示，如 rating=4 -> ★★★★☆）
     * @param {number} rating 评分
     * @returns {string}
     */
    starText(rating) {
      const n = Math.round(Number(rating || 0));
      return '★★★★★'.slice(0, n) + '☆☆☆☆☆'.slice(0, 5 - n);
    },

    /**
     * 时间格式化（ISO -> yyyy-MM-dd HH:mm）
     * @param {string} iso ISO 时间串
     * @returns {string}
     */
    fmtTime(iso) {
      return (iso || '').replace('T', ' ').substring(0, 16);
    }
  }
});
