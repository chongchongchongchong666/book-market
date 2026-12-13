/* ============================================================
   merchant.js · 商家工作台逻辑
   职责：商品管理（编辑/库存/上下架/删除）、新书入库表单、
        封面上传、操作日志分页 —— Tab 分区交互
   ============================================================ */
import { bootstrap } from './boot.js';
import { api, apiGet, uploadFile, money, validateGoodsForm } from './api.js';
import { toast } from './store.js';

/** 空白入库表单模板 */
function emptyForm() {
  return {
    id: null, name: '', author: '', publisher: '', price: '', stock: '',
    conditionGrade: '', categoryId: '', conditionDesc: '', coverImage: '',
    description: '', status: 1
  };
}

bootstrap({
  data() {
    const d = this.$boot.pageData;
    return {
      tab: 'goods',                 // goods=商品管理 / create=新书入库 / logs=操作日志
      myGoods: d.myGoods || [],     // 当前页商品列表（服务端 LIMIT 分页）
      goodsTotal: 0,                // 商品总数据量
      goodsPage: 1,                 // 当前页码
      goodsPageSize: 10,            // 每页显示条数（可自定义）
      goodsTotalPages: 1,           // 总页数
      goodsKeyword: '',             // 搜索关键字（与分页联动）
      goodsJumpInput: null,         // 页码跳转输入
      categories: d.categories || [],
      logs: d.logs || [],           // 操作日志（分页加载）
      logPage: 1,
      logFinished: false,
      form: emptyForm(),
      uploadPreview: ''             // 封面预览地址
    };
  },
  methods: {
    money,

    /**
     * 分页加载商品列表（服务端 LIMIT 分页，大数据量性能稳定）
     * @param {number} page 目标页码
     */
    async loadGoods(page) {
      const target = Math.max(1, page || 1);
      const result = await apiGet('/merchant/goods/api/page?page=' + target +
        '&pageSize=' + this.goodsPageSize +
        (this.goodsKeyword ? '&keyword=' + encodeURIComponent(this.goodsKeyword) : ''));
      if (result.code !== 200) return;
      const d = result.data;
      this.myGoods = d.list;
      this.goodsTotal = d.total;
      this.goodsPage = d.page;
      this.goodsTotalPages = Math.max(1, Math.ceil(d.total / d.pageSize));
      this.goodsJumpInput = this.goodsPage;
    },

    /**
     * 关键字搜索（回到第 1 页，筛选结果同样分页展示）
     */
    searchGoods() {
      this.loadGoods(1);
    },

    /**
     * 切换每页显示条数（回到第 1 页）
     */
    changePageSize() {
      this.loadGoods(1);
    },

    /**
     * 页码跳转（边界保护）
     */
    jumpGoodsPage() {
      const target = Math.min(this.goodsTotalPages, Math.max(1, Number(this.goodsJumpInput) || 1));
      this.loadGoods(target);
    },

    /**
     * 时间格式化（ISO -> MM-dd HH:mm）
     * @param {string} iso ISO 时间串
     * @returns {string}
     */
    fmtTime(iso) {
      return (iso || '').replace('T', ' ').substring(5, 16);
    },

    /**
     * 切换 Tab（带滑动淡入由 CSS transition 处理）
     * @param {string} name Tab 标识
     */
    switchTab(name) {
      this.tab = name;
    },

    /**
     * 进入编辑模式：接口取详情回填表单
     * @param {object} g 商品行
     */
    async editGoods(g) {
      const result = await apiGet('/merchant/goods/api/' + g.id);
      if (result.code !== 200) return;
      const d = result.data;
      this.form = {
        id: d.id, name: d.name, author: d.author, publisher: d.publisher,
        price: d.price, stock: d.stock, conditionGrade: d.conditionGrade,
        categoryId: d.categoryId, conditionDesc: d.conditionDesc,
        coverImage: d.coverImage, description: d.description || '', status: d.status
      };
      this.uploadPreview = d.coverImage;
      this.tab = 'create';
      toast.show('已进入编辑模式，修改后点击保存');
    },

    /**
     * 保存商品（新增入库 / 修改二合一）
     */
    async saveGoods() {
      // 前端校验（与后端 GoodsForm 注解双重校验）
      const error = validateGoodsForm(this.form);
      if (error) { toast.show(error, 'error'); return; }
      const payload = Object.assign({}, this.form, {
        price: Number(this.form.price),
        stock: Number(this.form.stock),
        categoryId: Number(this.form.categoryId)
      });
      const result = await api('/merchant/goods/save', payload);
      if (result.code === 200) {
        toast.show(this.form.id ? '商品修改成功' : '商品入库成功');
        // 局部刷新商品列表（保持分页与搜索状态），并回到列表页
        this.resetForm();
        this.switchTab('goods');
        this.loadGoods(this.goodsPage);
      }
    },

    /**
     * 重置表单回入库模式
     */
    resetForm() {
      this.form = emptyForm();
      this.uploadPreview = '';
    },

    /**
     * 上传封面：成功后回填地址 + 预览
     * @param {Event} e 文件选择事件
     */
    async onUpload(e) {
      const file = e.target.files && e.target.files[0];
      if (!file) return;
      const result = await uploadFile('/merchant/upload', file);
      if (result.code === 200) {
        this.form.coverImage = result.data;
        this.uploadPreview = result.data;
        toast.show('图片上传成功');
      } else {
        toast.show(result.message || '上传失败', 'error');
      }
      e.target.value = '';
    },

    /**
     * 行内保存库存
     * @param {object} g 商品行
     */
    async saveStock(g) {
      const stock = Number(g.stock);
      if (isNaN(stock) || stock < 0 || stock > 9999) {
        toast.show('库存必须在 0~9999 之间', 'error');
        return;
      }
      const result = await api('/merchant/goods/stock', { id: g.id, stock });
      if (result.code === 200) toast.show('库存已更新');
    },

    /**
     * 切换上下架状态
     * @param {object} g 商品行
     */
    async toggleStatus(g) {
      const result = await api('/merchant/goods/status', { id: g.id, status: g.status === 1 ? 0 : 1 });
      if (result.code === 200) {
        g.status = g.status === 1 ? 0 : 1;
        toast.show(result.message);
      }
    },

    /**
     * 删除商品（逻辑删除）
     * @param {object} g 商品行
     */
    async deleteGoods(g) {
      if (!confirm('确定删除「' + g.name + '」吗？删除后前台将不再展示。')) return;
      const result = await api('/merchant/goods/delete', { id: g.id });
      if (result.code === 200) {
        toast.show('商品已删除');
        // 刷新当前页（当页删空时自动回退上一页）
        const nextPage = this.myGoods.length === 1 && this.goodsPage > 1 ? this.goodsPage - 1 : this.goodsPage;
        this.loadGoods(nextPage);
      }
    },

    /**
     * 加载更多操作日志（分页追加）
     */
    async loadMoreLogs() {
      const result = await apiGet('/merchant/logs/api?page=' + (this.logPage + 1));
      if (result.code !== 200) return;
      if (result.data.list.length === 0) {
        this.logFinished = true;
        toast.show('没有更多日志了');
        return;
      }
      this.logPage++;
      this.logs = this.logs.concat(result.data.list);
    }
  },
  mounted() {
    // 进入页面即按分页加载商品列表（服务端 LIMIT 分页）
    this.loadGoods(1);
  }
});
