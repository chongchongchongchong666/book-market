/* ============================================================
   finance.js · 流水数据看板逻辑（流水管理员专属）
   职责：周期筛选（日/周/月）、每日销售统计、销量最高最低书籍、
        五维度雷达图（SVG 纯前端渲染）、退货退款审核、Excel 导出
   ============================================================ */
import { bootstrap } from './boot.js';
import { api, apiGet, money } from './api.js';
import { toast } from './store.js';

bootstrap({
  data() {
    return {
      preset: 'week',        // 预设周期：day=今日 / week=近7天 / month=近30天 / custom=自定义
      start: '',             // 开始日期
      end: '',               // 结束日期
      daily: [],             // 每日销售统计行
      rank: { top: [], bottom: [] },   // 销量最高/最低书籍
      radar: { dims: [], raw: {} },    // 雷达五维度 + 原始指标
      returns: [],           // 退货流水列表
      returnTotal: 0,
      returnPage: 1,
      statusFilter: '',      // 退货状态过滤
      /* ---------- 用户购买明细（按用户拆分） ---------- */
      purchaseUsers: [],     // 用户购买分组列表
      expandedUserId: null,  // 当前展开明细的用户ID
      userDetailRows: [],    // 展开用户的购买明细行
      /* ---------- SVG 雷达图几何参数 ---------- */
      cx: 160,               // 圆心 X
      cy: 150,               // 圆心 Y
      radius: 100            // 外接半径
    };
  },
  computed: {
    /**
     * 雷达数据多边形顶点串（按维度分值计算）
     * @returns {string} SVG polygon points
     */
    dataPoints() {
      return (this.radar.dims || [])
        .map((d, i) => {
          const p = this.vertex(i, Number(d.value) / 100);
          return p.x + ',' + p.y;
        })
        .join(' ');
    }
  },
  methods: {
    money,

    /**
     * 设置预设周期并重新加载全部数据
     * @param {string} name 周期标识
     */
    setPreset(name) {
      this.preset = name;
      const today = new Date();
      const fmt = (d) => d.toISOString().substring(0, 10);
      if (name === 'day') {
        this.start = fmt(today);
        this.end = fmt(new Date(today.getTime() + 24 * 3600 * 1000));
      } else if (name === 'week') {
        this.start = fmt(new Date(today.getTime() - 6 * 24 * 3600 * 1000));
        this.end = fmt(new Date(today.getTime() + 24 * 3600 * 1000));
      } else if (name === 'month') {
        this.start = fmt(new Date(today.getTime() - 29 * 24 * 3600 * 1000));
        this.end = fmt(new Date(today.getTime() + 24 * 3600 * 1000));
      }
      this.loadAll();
    },

    /**
     * 加载全部统计数据（日统计/榜单/雷达/用户购买分组）
     */
    async loadAll() {
      if (!this.start || !this.end) return;
      // 四个统计接口并行请求（end 含当日需 +1 天作为不含边界）
      const endExclusive = this.nextDay(this.end);
      const [dailyRes, rankRes, radarRes, usersRes] = await Promise.all([
        apiGet('/finance/api/daily?start=' + this.start + '&end=' + endExclusive),
        apiGet('/finance/api/rank?start=' + this.start + '&end=' + endExclusive + '&top=5'),
        apiGet('/finance/api/radar?start=' + this.start + '&end=' + endExclusive),
        apiGet('/finance/api/purchases/users?start=' + this.start + '&end=' + endExclusive)
      ]);
      if (dailyRes.code === 200) this.daily = dailyRes.data;
      if (rankRes.code === 200) this.rank = rankRes.data;
      if (radarRes.code === 200) {
        this.radar.dims = radarRes.data.dimensions || [];
        this.radar.raw = radarRes.data.raw || {};
      }
      if (usersRes.code === 200) {
        this.purchaseUsers = usersRes.data;
        this.expandedUserId = null;
        this.userDetailRows = [];
      }
    },

    /**
     * 日期 +1 天（统计区间为左闭右开）
     * @param {string} dateStr yyyy-MM-dd
     * @returns {string}
     */
    nextDay(dateStr) {
      const d = new Date(dateStr + 'T00:00:00');
      d.setDate(d.getDate() + 1);
      return d.toISOString().substring(0, 10);
    },

    /* ==================== 雷达图 SVG 几何 ==================== */

    /**
     * 计算雷达图顶点坐标
     * @param {number} i      维度序号（0~4）
     * @param {string} ratio  半径比例（0~1.22，>1 用于标签外放）
     * @returns {object} {x, y}
     */
    vertex(i, ratio) {
      const angle = -Math.PI / 2 + (i * 2 * Math.PI) / 5;   // 五等分，从正上方开始
      return {
        x: +(this.cx + Math.cos(angle) * this.radius * ratio).toFixed(1),
        y: +(this.cy + Math.sin(angle) * this.radius * ratio).toFixed(1)
      };
    },

    /**
     * 网格环多边形顶点串
     * @param {number} ringRatio 环半径比例
     * @returns {string} SVG polygon points
     */
    ringPoints(ringRatio) {
      return [0, 1, 2, 3, 4]
        .map((i) => {
          const p = this.vertex(i, ringRatio);
          return p.x + ',' + p.y;
        })
        .join(' ');
    },

    /* ==================== 用户购买明细（按用户拆分导出） ==================== */

    /**
     * 展开/收起某用户的购买明细（展开时拉取明细行）
     * @param {object} u 用户分组行
     */
    async toggleUser(u) {
      if (this.expandedUserId === u.userId) {
        this.expandedUserId = null;
        this.userDetailRows = [];
        return;
      }
      this.expandedUserId = u.userId;
      const endExclusive = this.nextDay(this.end);
      const result = await apiGet('/finance/api/purchases/user/' + u.userId +
        '?start=' + this.start + '&end=' + endExclusive);
      if (result.code === 200) {
        this.userDetailRows = result.data;
      }
    },

    /**
     * 导出单个用户独立 Excel 明细表（一位用户一份文件）
     * @param {object} u 用户分组行
     */
    exportUser(u) {
      window.location.href = '/finance/api/export/user/' + u.userId +
        '?start=' + this.start + '&end=' + this.nextDay(this.end);
    },

    /**
     * 导出全部用户明细 ZIP（每位用户一份独立 Excel，不合并）
     */
    exportAllUsers() {
      if (!this.purchaseUsers.length) {
        toast.show('所选周期内暂无用户购买数据', 'error');
        return;
      }
      window.location.href = '/finance/api/export/users' +
        '?start=' + this.start + '&end=' + this.nextDay(this.end);
    },

    /* ==================== 退货审核 ==================== */

    /**
     * 加载退货流水列表
     * @param {string} status 状态过滤（''=全部）
     */
    async loadReturns(status) {
      this.statusFilter = status;
      this.returnPage = 1;
      const url = '/finance/api/returns?page=1' + (status ? '&status=' + status : '');
      const result = await apiGet(url);
      if (result.code === 200) {
        this.returns = result.data.list;
        this.returnTotal = result.data.total;
      }
    },

    /**
     * 加载更多退货流水
     */
    async loadMoreReturns() {
      this.returnPage++;
      const url = '/finance/api/returns?page=' + this.returnPage + (this.statusFilter ? '&status=' + this.statusFilter : '');
      const result = await apiGet(url);
      if (result.code === 200) {
        this.returns = this.returns.concat(result.data.list);
      }
    },

    /**
     * 审核退货申请（通过自动退款 / 驳回）
     * @param {object} r      退货单行
     * @param {boolean} approve 是否通过
     */
    async audit(r, approve) {
      // 二次确认（退款为资金操作）
      const tip = approve
        ? '确认审核通过？将自动退款 ¥' + this.money(r.orderAmount) + ' 并同步更新订单与库存'
        : '确认驳回该退货申请？';
      if (!window.confirm(tip)) return;
      const result = await api('/finance/api/return/audit', {
        returnId: r.id,
        approve: approve,
        remark: approve ? '审核通过，自动退款' : '不符合退货条件'
      });
      if (result.code === 200) {
        toast.show(result.message);
        this.loadReturns(this.statusFilter);
        this.loadAll();   // 退款联动后刷新统计数据（误差率 0 实时联动）
      }
    },

    /* ==================== 报表导出 ==================== */

    /**
     * 导出周期统计报表 Excel（浏览器直接下载）
     */
    exportExcel() {
      if (!this.start || !this.end) {
        toast.show('请先选择统计周期', 'error');
        return;
      }
      window.location.href = '/finance/api/export?start=' + this.start + '&end=' + this.nextDay(this.end);
    },

    /* ==================== 工具函数 ==================== */

    /**
     * 金额格式化（两位小数）
     * @param {number} v 金额
     * @returns {string}
     */
    fmtMoney(v) {
      return Number(v || 0).toFixed(2);
    },

    /**
     * 日期展示格式（yyyy-MM-dd -> MM-dd）
     * @param {string} d 日期
     * @returns {string}
     */
    fmtDate(d) {
      return String(d || '').substring(5);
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
     * 时间格式化（ISO -> 精确到秒 yyyy-MM-dd HH:mm:ss）
     * @param {string} iso ISO 时间串
     * @returns {string}
     */
    fmtTimeSec(iso) {
      return (iso || '').replace('T', ' ').substring(0, 19);
    }
  },
  mounted() {
    // 默认加载近 7 天数据 + 退货列表
    this.setPreset('week');
    this.loadReturns('');
  }
});
