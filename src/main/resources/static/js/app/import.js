/* ============================================================
   import.js · PDF 导入自动上架向导逻辑
   职责：拖拽/点击上传（分片断点续传 + 进度百分比 + 取消清理）、
        解析结果回填、商品信息编辑（草稿实时保存）、
        上架提交、上传历史（失败重试 / 二次上架）
   ============================================================ */
import { bootstrap } from './boot.js';
import { api, apiGet, uploadFile, uploadWithProgress, validateGoodsForm } from './api.js';
import { toast } from './store.js';

/** 单文件大小上限：500MB（与后端 MAX_FILE_SIZE 一致） */
const MAX_FILE_SIZE = 500 * 1024 * 1024;

/**
 * 空白商品表单模板（与后端 GoodsForm 字段对齐）
 * @returns {object} 表单对象
 */
function emptyForm() {
  return {
    name: '', author: '', publisher: '', price: '', stock: 10,
    conditionGrade: 'NEW', categoryId: '', conditionDesc: '电子书全新，PDF 在线阅读，无实体磨损问题',
    coverImage: '', description: '', tags: '', saleRule: '电子书虚拟发货，付款后可在线试读前20页'
  };
}

bootstrap({
  data() {
    const d = this.$boot.pageData;
    return {
      step: 'upload',              // upload=上传 / edit=编辑 / done=完成
      categories: d.categories || [],
      /* ---------- 上传态 ---------- */
      file: null,                  // 当前选择的文件
      fileName: '',                // 文件名（展示）
      uploading: false,            // 上传中标志
      dragOver: false,             // 拖拽悬停高亮
      progress: 0,                 // 上传进度百分比
      statusText: '',              // 当前状态说明（上传/解析中）
      uploadId: '',                // 分片上传会话ID
      totalChunks: 0,              // 分片总数
      uploadError: '',             // 上传/解析错误提示（含处理建议）
      cancelModal: false,          // 取消二次确认弹层
      pollTimer: null,             // 解析状态轮询定时器
      pollCount: 0,                // 轮询次数（超时保护）
      /* ---------- 解析与编辑态 ---------- */
      task: {},                    // 导入任务（解析结果）
      tocList: [],                 // 目录结构列表
      tocOpen: false,              // 目录展开开关
      form: emptyForm(),           // 商品信息表单
      savedAt: '',                 // 草稿自动保存时间提示
      saveTimer: null,             // 自动保存防抖定时器
      publishing: false,           // 上架提交中
      doneInfo: { name: '', goodsId: null },  // 上架完成信息
      /* ---------- 上传历史 ---------- */
      history: [],                 // 历史列表
      historyPage: 1,
      historyTotal: 0
    };
  },
  computed: {
    /**
     * 当前步骤序号（驱动步骤条高亮）
     * @returns {number} 1~4
     */
    stepIndex() {
      if (this.step === 'edit') return 3;
      if (this.step === 'done') return 4;
      return this.uploading ? 2 : 1;
    }
  },
  methods: {
    /* ==================== 文件选择与校验 ==================== */

    /**
     * 点击选择文件回调
     * @param {Event} e 文件输入事件
     */
    onPick(e) {
      const file = e.target.files && e.target.files[0];
      e.target.value = '';
      if (file) this.startUpload(file);
    },

    /**
     * 拖拽释放文件回调
     * @param {DragEvent} e 拖拽事件
     */
    onDrop(e) {
      this.dragOver = false;
      const file = e.dataTransfer.files && e.dataTransfer.files[0];
      if (file) this.startUpload(file);
    },

    /**
     * 文件合法性校验（PDF 后缀 + 500MB 上限），返回错误信息或 null
     * @param {File} file 文件对象
     * @returns {string|null} 错误提示（null=通过）
     */
    validateFile(file) {
      if (!/\.pdf$/i.test(file.name)) {
        return '仅支持上传 PDF 格式的书籍文件（.pdf），请重新选择';
      }
      if (file.size <= 0) {
        return '文件内容为空，请确认文件完整后重新选择';
      }
      if (file.size > MAX_FILE_SIZE) {
        return '文件大小超过 500MB 限制，请压缩或拆分书籍后重新上传';
      }
      return null;
    },

    /* ==================== 分片上传（断点续传） ==================== */

    /**
     * 启动上传：初始化会话（自动断点续传）→ 逐片上传 → 完成解析
     * @param {File} file 文件对象
     */
    async startUpload(file) {
      // 1. 前端预校验（后端二次校验兜底）
      const error = this.validateFile(file);
      if (error) {
        this.uploadError = error;
        toast.show(error, 'error');
        return;
      }
      this.file = file;
      this.fileName = file.name;
      this.uploadError = '';
      // 2. 初始化上传会话（同名同大小的未完成任务自动恢复进度）
      const result = await api('/merchant/import/upload/init', {
        fileName: file.name, fileSize: file.size
      });
      if (result.code !== 200) {
        this.uploadError = result.message || '上传初始化失败，请重试';
        return;
      }
      const d = result.data;
      this.uploadId = d.uploadId;
      this.totalChunks = d.totalChunks;
      this.uploading = true;
      this.progress = Math.floor(d.uploadedSize / d.fileSize * 100);
      this.statusText = d.resumable
        ? `检测到未完成的上传任务，已从 ${this.progress}% 处继续（断点续传）`
        : '正在上传文件分片…';
      // 3. 从断点位置继续逐片上传
      await this.uploadChunks(file, d);
    },

    /**
     * 逐片上传文件（每片 2MB，带实时进度）
     * @param {File} file 文件对象
     * @param {object} d 上传会话信息（chunkSize/uploadedSize/totalChunks）
     */
    async uploadChunks(file, d) {
      const chunkSize = d.chunkSize;
      const startChunk = Math.floor(d.uploadedSize / chunkSize);
      try {
        for (let i = startChunk; i < d.totalChunks; i++) {
          const start = i * chunkSize;
          const end = Math.min(start + chunkSize, file.size);
          const blob = file.slice(start, end);
          const formData = new FormData();
          formData.append('uploadId', this.uploadId);
          formData.append('index', String(i));
          formData.append('file', blob, 'chunk_' + i + '.bin');
          this.statusText = `正在上传第 ${i + 1}/${d.totalChunks} 片…`;
          // 单片上传（带片内进度，驱动整体进度条平滑增长）
          const resp = await uploadWithProgress('/merchant/import/upload/chunk', formData, (loaded) => {
            this.progress = Math.min(99, Math.floor((start + loaded) / file.size * 100));
          });
          if (resp.code !== 200) {
            throw new Error(resp.message || '分片上传失败');
          }
          this.progress = Math.min(99, Math.floor(end / file.size * 100));
        }
        // 4. 全部分片完成：触发合并 + 解析
        this.progress = 100;
        this.statusText = '文件上传完成，正在校验 PDF 格式并解析书籍信息…';
        await this.finishUpload();
      } catch (e) {
        console.error('上传中断：', e);
        this.uploading = false;
        this.uploadError = '上传中断：' + (e.message || '网络异常') +
          '。已上传的分片已保留，可稍后从「上传历史」继续（断点续传）。';
        toast.show('上传中断，可从上传历史继续', 'error');
      }
    },

    /**
     * 完成上传：分片完整性校验秒回 → 后台异步解析 → 轮询获取解析结果
     */
    async finishUpload() {
      const result = await api('/merchant/import/upload/finish', { uploadId: this.uploadId });
      if (result.code !== 200) {
        this.uploading = false;
        this.uploadError = result.message || '解析任务提交失败';
        toast.show(result.message || '解析任务提交失败', 'error');
        this.loadHistory(1);
        return;
      }
      // 后台解析中：进入轮询等待（大文件约 1~3 分钟，不阻塞页面）
      this.task = result.data;
      this.statusText = '正在后台解析书籍信息…（大文件约需 1~3 分钟，完成后自动进入编辑）';
      toast.show('解析任务已提交，正在后台解析');
      this.startPolling(result.data.id);
    },

    /**
     * 轮询任务解析状态（异步解析结果获取）
     * PARSED → 回填表单进入编辑；FAILED → 展示中文错误提示
     * @param {number} taskId 任务ID
     */
    startPolling(taskId) {
      this.stopPolling();
      this.pollCount = 0;
      this.pollTimer = setInterval(async () => {
        this.pollCount++;
        // 轮询超时保护（约 10 分钟）：提示用户从历史记录关注结果
        if (this.pollCount > 400) {
          this.stopPolling();
          this.uploading = false;
          this.uploadError = '解析耗时较长仍未完成，任务仍在后台继续，稍后可在「上传历史」查看结果';
          return;
        }
        const result = await apiGet('/merchant/import/task/' + taskId);
        if (result.code !== 200) return;
        const t = result.data;
        if (t.status === 'PARSED') {
          // 解析成功：回填任务信息与表单，进入编辑步骤
          this.stopPolling();
          this.task = t;
          this.tocList = this.parseToc(t.tocJson);
          this.fillForm(t);
          this.uploading = false;
          this.step = 'edit';
          window.scrollTo({ top: 0, behavior: 'smooth' });
          toast.show('PDF 解析成功，信息已自动填充');
          this.loadHistory(1);
        } else if (t.status === 'FAILED') {
          // 解析失败：展示中文错误提示（支持历史列表一键重试）
          this.stopPolling();
          this.uploading = false;
          this.uploadError = t.errorMsg || 'PDF 解析失败，请点击重新选择文件';
          toast.show('PDF 解析失败', 'error');
          this.loadHistory(1);
        }
        // PARSING：继续等待下一轮轮询
      }, 1500);
    },

    /**
     * 停止轮询并清理定时器
     */
    stopPolling() {
      if (this.pollTimer) {
        clearInterval(this.pollTimer);
        this.pollTimer = null;
      }
    },

    /**
     * 解析目录 JSON 为列表
     * @param {string} json 目录 JSON 字符串
     * @returns {Array} 目录条目数组
     */
    parseToc(json) {
      try {
        return JSON.parse(json || '[]');
      } catch (e) {
        return [];
      }
    },

    /* ==================== 取消上传（二次确认 + 清理） ==================== */

    /**
     * 确认取消上传：调用后端清理临时资源并重置界面
     */
    async confirmCancel() {
      this.cancelModal = false;
      const result = await api('/merchant/import/upload/cancel', { uploadId: this.uploadId });
      this.resetUpload();
      toast.show(result.code === 200 ? '上传已取消，临时资源已清理' : (result.message || '取消失败'), result.code === 200 ? 'success' : 'error');
      this.loadHistory(1);
    },

    /**
     * 重置上传区状态（回步骤 1）
     */
    resetUpload() {
      this.stopPolling();
      this.uploading = false;
      this.progress = 0;
      this.statusText = '';
      this.uploadId = '';
      this.uploadError = '';
      this.step = 'upload';
    },

    /* ==================== 编辑与草稿实时保存 ==================== */

    /**
     * 解析结果回填商品表单（草稿存在时优先恢复草稿）
     * @param {object} task 导入任务
     */
    fillForm(task) {
      let draft = null;
      try {
        draft = task.draftJson ? JSON.parse(task.draftJson) : null;
      } catch (e) {
        draft = null;
      }
      // 解析结果 -> 表单默认值 -> 草稿覆盖（用户已编辑的内容优先）
      this.form = Object.assign(emptyForm(), {
        name: task.title || '',
        author: task.author || '',
        publisher: task.publisher || '',
        coverImage: task.coverPath || ''
      }, draft || {});
    },

    /**
     * 草稿自动保存（防抖 800ms，输入停顿后自动落库）
     */
    autoSave() {
      if (this.saveTimer) clearTimeout(this.saveTimer);
      this.saveTimer = setTimeout(() => this.saveDraftNow(true), 800);
    },

    /**
     * 立即保存草稿
     * @param {boolean} silent 静默模式（不弹 toast，仅角标提示）
     */
    async saveDraftNow(silent) {
      if (!this.task.id) return;
      const result = await api('/merchant/import/draft', {
        taskId: this.task.id,
        draftJson: JSON.stringify(this.form)
      }, { silent401: false });
      if (result.code === 200) {
        const now = new Date();
        this.savedAt = ('0' + now.getHours()).slice(-2) + ':' + ('0' + now.getMinutes()).slice(-2);
        if (!silent) toast.show('草稿已保存');
      }
    },

    /**
     * 更换封面图片（上传后回填地址）
     * @param {Event} e 文件选择事件
     */
    async onCoverUpload(e) {
      const file = e.target.files && e.target.files[0];
      e.target.value = '';
      if (!file) return;
      const result = await uploadFile('/merchant/upload', file);
      if (result.code === 200) {
        this.form.coverImage = result.data;
        this.saveDraftNow(true);
        toast.show('封面已更新');
      } else {
        toast.show(result.message || '封面上传失败', 'error');
      }
    },

    /* ==================== 上架 ==================== */

    /**
     * 确认上架：全量校验 -> 创建可售商品 -> 生成 20 页试读资源 -> 成功反馈
     */
    async publish() {
      // 1. 前端校验（与后端 GoodsForm 注解双重校验）
      const error = validateGoodsForm(this.form);
      if (error) {
        toast.show(error, 'error');
        return;
      }
      this.publishing = true;
      // 2. 提交上架（数字字段类型转换）
      const payload = Object.assign({}, this.form, {
        price: Number(this.form.price),
        stock: Number(this.form.stock),
        categoryId: Number(this.form.categoryId)
      });
      const result = await api('/merchant/import/publish', {
        taskId: this.task.id, goods: payload
      });
      this.publishing = false;
      if (result.code === 200) {
        // 3. 成功反馈 + 跳转指引（商品详情 / 继续导入）
        this.doneInfo = { name: this.form.name, goodsId: result.data.goodsId };
        this.step = 'done';
        window.scrollTo({ top: 0, behavior: 'smooth' });
        toast.show('上架成功，商品已全平台可售');
        this.loadHistory(1);
      }
    },

    /**
     * 继续导入新书籍（重置向导回步骤 1）
     */
    continueImport() {
      this.resetUpload();
      this.task = {};
      this.tocList = [];
      this.form = emptyForm();
      this.savedAt = '';
      window.scrollTo({ top: 0, behavior: 'smooth' });
    },

    /* ==================== 上传历史（重试 / 二次上架） ==================== */

    /**
     * 加载上传历史（分页）
     * @param {number} page 页码（1=覆盖，>1=追加）
     */
    async loadHistory(page) {
      const result = await apiGet('/merchant/import/history?page=' + page);
      if (result.code !== 200) return;
      const d = result.data;
      this.historyPage = page;
      this.historyTotal = d.total;
      this.history = page === 1 ? d.list : this.history.concat(d.list);
    },

    /**
     * 失败任务一键重试（恢复分片上传或提交后台重新解析）
     * @param {object} t 历史任务行
     */
    async retryTask(t) {
      const result = await api('/merchant/import/retry', { taskId: t.id });
      if (result.code !== 200) return;
      const d = result.data;
      if (d.mode === 'REPARSE') {
        // 后台重新解析：进入解析中状态并轮询结果
        this.resetUpload();
        this.uploading = true;
        this.statusText = '正在后台重新解析书籍信息…（完成后自动进入编辑）';
        toast.show('重新解析任务已提交');
        this.startPolling(d.taskId);
      } else {
        // 上传阶段失败：引导重新选择同一文件（断点续传）
        toast.show('请重新选择相同的 PDF 文件继续断点续传');
        this.$refs.fileInput.click();
      }
      this.loadHistory(1);
    },

    /**
     * 继续未完成的上传（引导选择同一文件触发断点续传）
     * @param {object} t 历史任务行
     */
    resumeTask(t) {
      toast.show('请选择相同的 PDF 文件（' + t.fileName + '）继续断点续传');
      this.$refs.fileInput.click();
    },

    /**
     * 编辑解析完成的任务（进入编辑步骤）
     * @param {object} t 历史任务行
     */
    async editTask(t) {
      const result = await apiGet('/merchant/import/task/' + t.id);
      if (result.code !== 200) return;
      this.task = result.data;
      this.tocList = this.parseToc(result.data.tocJson);
      this.fillForm(result.data);
      this.step = 'edit';
      window.scrollTo({ top: 0, behavior: 'smooth' });
    },

    /**
     * 二次上架：复制已上架任务为新任务后进入编辑确认
     * @param {object} t 历史任务行
     */
    async relistTask(t) {
      const result = await api('/merchant/import/relist', { taskId: t.id });
      if (result.code !== 200) return;
      toast.show('已创建二次上架任务，请确认商品信息后上架');
      await this.editTask({ id: result.data.taskId });
      this.loadHistory(1);
    },

    /* ==================== 工具函数 ==================== */

    /**
     * 文件大小格式化（B/KB/MB/GB）
     * @param {number} bytes 字节数
     * @returns {string}
     */
    fmtSize(bytes) {
      if (!bytes && bytes !== 0) return '—';
      if (bytes < 1024) return bytes + ' B';
      if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
      if (bytes < 1024 * 1024 * 1024) return (bytes / 1024 / 1024).toFixed(1) + ' MB';
      return (bytes / 1024 / 1024 / 1024).toFixed(2) + ' GB';
    },

    /**
     * 时间格式化（ISO -> MM-dd HH:mm）
     * @param {string} iso ISO 时间串
     * @returns {string}
     */
    fmtTime(iso) {
      return (iso || '').replace('T', ' ').substring(5, 16);
    }
  },
  mounted() {
    // 进入页面即加载上传历史
    this.loadHistory(1);
  },
  beforeUnmount() {
    // 页面离开时清理轮询定时器，防止后台泄漏请求
    this.stopPolling();
  }
});
