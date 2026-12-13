/* ============================================================
   preview.js · 图书在线预览阅读器（PDF.js）
   能力：翻页 / 缩放（放大·缩小·适应宽度）/ 进度跳转 / 目录导航
   渲染：pdf.js Canvas 渲染，容器宽度自适应（PC + 移动端）
   ============================================================ */
import { bootstrap } from './boot.js';

bootstrap({
  data() {
    const d = this.$boot.pageData;
    return {
      goods: d.goods || {},
      goodsId: (d.goods || {}).id,
      ebook: d.ebook || null,
      fileType: d.ebook ? (d.ebook.fileType || 'PDF').toUpperCase() : 'PDF',
      loading: true,           // 文档加载中
      error: '',               // 错误提示
      pdfDoc: null,            // pdf.js 文档对象
      page: 1,                 // 当前页码
      pageInput: 1,            // 页码输入框
      totalPages: 1,           // 总页数
      zoom: 1,                 // 缩放倍率
      baseScale: 1,            // 适应宽度基准倍率
      outline: [],             // PDF 目录树（原始）
      flatOutline: [],         // 目录扁平化（缩进展示）
      tocOpen: false,          // 目录侧栏开关
      textContent: ''          // TXT 文档内容
    };
  },
  methods: {
    /**
     * 初始化文档加载（按类型分发）
     */
    async initDocument() {
      if (!this.ebook) {
        this.loading = false;
        this.error = '本书暂未提供在线预览文档';
        return;
      }
      if (this.fileType === 'TXT') {
        await this.loadText();
      } else {
        await this.loadPdf();
      }
    },

    /**
     * 加载并渲染 PDF（pdf.js）
     * 文件地址使用受控接口 /ebook/file/{goodsId}：
     * 仅输出「前 20 页预览文档」且以内联方式输出，源 PDF 永不对外提供（版权保护）
     */
    async loadPdf() {
      try {
        // 配置 worker（本地 vendor）
        pdfjsLib.GlobalWorkerOptions.workerSrc = '/js/vendor/pdf.worker.min.js';
        const doc = await pdfjsLib.getDocument('/ebook/file/' + this.goodsId).promise;
        // markRaw：阻止 Vue 响应式代理包装 pdf.js 对象（其内部私有字段会被 Proxy 破坏）
        this.pdfDoc = Vue.markRaw(doc);
        this.totalPages = this.pdfDoc.numPages;
        this.page = 1;
        this.pageInput = 1;
        // 获取目录并扁平化（dest 含 PDF 引用对象，同样需要 markRaw）
        const outline = await this.pdfDoc.getOutline();
        this.outline = (outline || []).map(item => this.markDest(item));
        this.flatOutline = this.flattenOutline(this.outline);
        // 计算适应宽度基准并首屏渲染
        await this.calcBaseScale();
        await this.renderPage();
        this.loading = false;
      } catch (e) {
        console.error('PDF 加载失败：', e);
        this.loading = false;
        this.error = '文档加载失败，请刷新重试';
      }
    },

    /**
     * 递归标记目录节点的 dest 为非响应式（保留 PDF 引用对象原生访问）
     * @param {object} item outline 节点
     * @returns {object} 处理后的节点
     */
    markDest(item) {
      const node = {
        title: item.title,
        dest: (item.dest && typeof item.dest === 'object') ? Vue.markRaw(item.dest) : item.dest,
        items: (item.items || []).map(child => this.markDest(child))
      };
      return node;
    },

    /**
     * 加载 TXT 文档（文本渲染，经受控接口输出）
     */
    async loadText() {
      try {
        const resp = await fetch('/ebook/file/' + this.goodsId);
        this.textContent = await resp.text();
        this.loading = false;
      } catch (e) {
        this.loading = false;
        this.error = '文档加载失败，请刷新重试';
      }
    },

    /**
     * 计算适应宽度基准倍率（容器宽 / 页面原始宽）
     */
    async calcBaseScale() {
      const rawPage = await this.pdfDoc.getPage(1);
      const viewport = rawPage.getViewport({ scale: 1 });
      const stage = this.$refs.stage;
      const available = (stage ? stage.clientWidth : 800) - 48;
      this.baseScale = Math.min(available / viewport.width, 2.5);
    },

    /**
     * 渲染当前页到 Canvas
     */
    async renderPage() {
      if (!this.pdfDoc) return;
      // getPage 返回值为局部变量，不进入 Vue 响应式系统，保持 pdf.js 原生对象
      const rawPage = await this.pdfDoc.getPage(this.page);
      const viewport = rawPage.getViewport({ scale: this.baseScale * this.zoom });
      const canvas = this.$refs.pdfCanvas;
      const ctx = canvas.getContext('2d');
      // 高清屏适配（devicePixelRatio）
      const dpr = window.devicePixelRatio || 1;
      canvas.width = viewport.width * dpr;
      canvas.height = viewport.height * dpr;
      canvas.style.width = viewport.width + 'px';
      canvas.style.height = viewport.height + 'px';
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      await rawPage.render({ canvasContext: ctx, viewport }).promise;
    },

    /**
     * 跳转到指定页（边界钳制）
     * @param {number} target 目标页码
     */
    async goPage(target) {
      if (!this.pdfDoc) return;
      const val = Math.min(this.totalPages, Math.max(1, Number(target) || 1));
      if (val !== this.page) {
        this.page = val;
      }
      this.pageInput = this.page;
      await this.renderPage();
    },

    /**
     * 放大（上限 300%）
     */
    async zoomIn() {
      this.zoom = Math.min(3, this.zoom + 0.2);
      await this.renderPage();
    },

    /**
     * 缩小（下限 50%）
     */
    async zoomOut() {
      this.zoom = Math.max(0.5, this.zoom - 0.2);
      await this.renderPage();
    },

    /**
     * 适应宽度（重置为基准倍率）
     */
    async fitWidth() {
      this.zoom = 1;
      await this.calcBaseScale();
      await this.renderPage();
    },

    /**
     * 目录树扁平化（带层级缩进）
     * @param {Array} items outline 节点
     * @param {number} level 层级
     * @returns {Array} 扁平目录数组
     */
    flattenOutline(items, level) {
      level = level || 0;
      const out = [];
      for (const item of items || []) {
        out.push({ title: item.title, dest: item.dest, level });
        if (item.items && item.items.length) {
          out.push(...this.flattenOutline(item.items, level + 1));
        }
      }
      return out;
    },

    /**
     * 目录点击跳转：解析 dest -> 目标页码
     * @param {object} item 目录项
     */
    async jumpToDest(item) {
      if (!this.pdfDoc || !item.dest) return;
      try {
        let dest = item.dest;
        if (typeof dest === 'string') {
          dest = await this.pdfDoc.getDestination(dest);
        }
        if (Array.isArray(dest) && dest[0]) {
          const index = await this.pdfDoc.getPageIndex(dest[0]);
          await this.goPage(index + 1);
          this.tocOpen = false;   // 移动端友好：跳转后收起目录
        }
      } catch (e) {
        console.warn('目录跳转失败：', e);
      }
    },

    /**
     * 键盘翻页支持（← → 方向键）
     * @param {KeyboardEvent} e 键盘事件
     */
    onKeydown(e) {
      if (e.key === 'ArrowLeft') this.goPage(this.page - 1);
      if (e.key === 'ArrowRight') this.goPage(this.page + 1);
    }
  },
  async mounted() {
    // 初始化文档加载 + 键盘翻页监听 + 窗口缩放自适应
    await this.initDocument();
    window.addEventListener('keydown', this.onKeydown);
    window.addEventListener('resize', async () => {
      if (this.pdfDoc) {
        await this.calcBaseScale();
        await this.renderPage();
      }
    });
  }
});
