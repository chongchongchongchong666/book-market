/* ============================================================
   manage-feedback.js · 管理端反馈审批台（ADMIN/MERCHANT/FINANCE）
   功能：全量反馈列表 + 状态/分类/关键字筛选 + 分页
        + 审批通过 / 审批驳回（防重复审批）+ 操作日志追溯
   状态机：PENDING待审批 → APPROVED审批通过 / REJECTED审批驳回（终态）
   权限：普通用户无权访问（后端拦截器鉴权 403）
   依赖：boot.js（Vue 挂载）· api.js（统一请求层）· store.js（toast 提示）
   ============================================================ */
import { bootstrap } from './boot.js';
import { api, apiGet } from './api.js';
import { toast } from './store.js';

/**
 * 时间格式化：ISO 时间串 -> yyyy-MM-dd HH:mm
 * @param {string} iso ISO 时间串
 * @returns {string}
 */
function fmtTime(iso) {
  if (!iso) return '';
  const s = String(iso).replace('T', ' ');
  return s.length >= 16 ? s.substring(0, 16) : s;
}

/* ---------- 反馈审批台页面应用 ---------- */
const manageFeedbackApp = {
  data() {
    const d = this.$boot.pageData || {};
    return {
      // 反馈分类候选（与后端 category 枚举对齐）
      categories: [
        { value: 'SUGGEST', label: '功能建议' },
        { value: 'BUG', label: '问题反馈' },
        { value: 'GOODS', label: '商品问题' },
        { value: 'SERVICE', label: '服务体验' },
        { value: 'OTHER', label: '其他' }
      ],
      query: { status: '', category: '', keyword: '' }, // 筛选条件
      list: [],            // 当前页反馈列表
      page: 1,             // 当前页码
      pageSize: 10,        // 每页条数
      total: 0,            // 筛选结果总数
      totalPages: 1,       // 总页数
      pendingCount: d.pendingCount || 0, // 待审批反馈数（服务端注入）
      // 审批对话框状态（通过/驳回共用）
      approveVisible: false,
      approveMode: 'APPROVE',  // APPROVE=通过 / REJECT=驳回
      current: null,           // 当前正在审批的反馈
      comment: '',             // 审批意见（通过意见 / 驳回理由）
      submitting: false,       // 审批防连点标记
      // 操作日志对话框状态
      logsVisible: false,
      logs: [],                // 当前反馈的操作日志
      logsLoading: false
    };
  },
  methods: {
    fmtTime,

    /**
     * 状态标签配色（待审批=橙 / 审批通过=绿 / 审批驳回=红）
     * @param {object} f 反馈对象
     * @returns {string} el-tag 的 type
     */
    statusType(f) {
      if (f.status === 'APPROVED') return 'success';
      if (f.status === 'REJECTED') return 'danger';
      return 'warning';
    },

    /**
     * 加载反馈分页列表（按当前筛选条件）
     */
    async load() {
      const q = this.query;
      const url = '/manage/feedback/api/list?page=' + this.page +
        '&pageSize=' + this.pageSize +
        (q.status ? '&status=' + encodeURIComponent(q.status) : '') +
        (q.category ? '&category=' + encodeURIComponent(q.category) : '') +
        (q.keyword ? '&keyword=' + encodeURIComponent(q.keyword) : '');
      const result = await apiGet(url);
      if (result.code === 200) {
        const d = result.data || {};
        this.list = d.list || [];
        this.total = d.total || 0;
        this.totalPages = Math.max(1, d.totalPages || 1);
      }
    },

    /**
     * 筛选条件变化后重置到第一页重新查询
     */
    reload() {
      this.page = 1;
      this.load();
    },

    /**
     * 分页跳转
     * @param {number} page 目标页码
     */
    async goPage(page) {
      this.page = Math.min(this.totalPages, Math.max(1, page || 1));
      await this.load();
    },

    /**
     * 刷新待审批角标（审批后待办数减一）
     */
    async refreshPending() {
      const result = await apiGet('/manage/feedback/api/pending');
      if (result.code === 200) {
        this.pendingCount = result.data || 0;
      }
    },

    /**
     * 打开审批对话框
     * @param {object} f 待审批的反馈对象
     * @param {string} mode 审批模式：APPROVE=通过 / REJECT=驳回
     */
    openApprove(f, mode) {
      this.current = f;
      this.approveMode = mode;
      this.comment = '';
      this.approveVisible = true;
    },

    /**
     * 提交审批（通过/驳回共用；成功后刷新列表与待办角标，
     * 后端自动写操作日志并通知反馈用户）
     */
    async submitApprove() {
      if (this.submitting) return; // 防连点
      const text = (this.comment || '').trim();
      if (text.length < 1 || text.length > 500) {
        toast.show(this.approveMode === 'APPROVE' ? '通过意见须为 1~500 个字符' : '驳回理由须为 1~500 个字符', 'error');
        return;
      }
      const isApprove = this.approveMode === 'APPROVE';
      this.submitting = true;
      // 通过传 comment，驳回传 reason（与后端参数约定一致）
      const payload = isApprove
        ? { id: String(this.current.id), comment: text }
        : { id: String(this.current.id), reason: text };
      const result = await api('/manage/feedback/api/' + (isApprove ? 'approve' : 'reject'), payload);
      this.submitting = false;
      if (result.code === 200) {
        toast.show(isApprove ? '审批通过，已通知反馈用户' : '已驳回，已通知反馈用户');
        this.approveVisible = false;
        await this.load();           // 刷新列表（状态变为 APPROVED / REJECTED）
        await this.refreshPending(); // 刷新待办角标
      } else if (result.code === 409) {
        // 重复审批边界：提示并刷新最新状态
        toast.show(result.message || '该反馈已被审批，请勿重复操作', 'error');
        this.approveVisible = false;
        await this.load();
        await this.refreshPending();
      }
    },

    /**
     * 打开操作日志对话框（提交/审批全链路追溯）
     * @param {object} f 反馈对象
     */
    async openLogs(f) {
      this.logsVisible = true;
      this.logs = [];
      this.logsLoading = true;
      const result = await apiGet('/manage/feedback/api/logs?id=' + f.id);
      this.logsLoading = false;
      if (result.code === 200) {
        this.logs = result.data || [];
      }
    }
  },

  /**
   * 页面挂载后拉取反馈列表
   */
  async mounted() {
    await this.load();
  }
};

/* ---------- 启动入口 ---------- */
bootstrap(manageFeedbackApp);
