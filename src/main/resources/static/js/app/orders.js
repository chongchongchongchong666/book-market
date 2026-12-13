/* ============================================================
   orders.js · 订单列表 / 订单详情页逻辑
   职责：订单渲染（含明细快照）、退货退款申请（原因+凭证）、
        滚动渐显增强
   ============================================================ */
import { bootstrap } from './boot.js';
import { api, uploadFile, money } from './api.js';
import { toast } from './store.js';

bootstrap({
  data() {
    const d = this.$boot.pageData;
    return {
      orders: d.orders || [],   // 订单列表（含明细）
      detail: d.detail || null, // 订单详情（详情页）
      /* ---------- 退货申请弹层 ---------- */
      returnModal: false,       // 弹层开关
      returnSubmitting: false,  // 提交中
      returnForm: {             // 退货表单
        orderId: null,
        orderNo: '',
        reasonType: '质量问题',
        detail: '',
        evidence: ''
      }
    };
  },
  methods: {
    money,
    /**
     * 订单状态中文名
     * @param {string} status 状态码
     * @returns {string}
     */
    statusName(status) {
      const map = {
        SUBMITTED: '待支付', PAID: '待收货', COMPLETED: '已完成',
        CANCELLED: '已取消', RETURNED: '已退货退款'
      };
      return map[status] || status;
    },

    /**
     * 跳转收银台（微信风格模拟支付）
     * @param {object} order 订单对象
     */
    goPay(order) {
      window.location.href = '/pay?orderId=' + order.id;
    },

    /**
     * 取消订单（仅待支付订单；后端回增库存并发送站内消息）
     * @param {object} order 订单对象
     */
    async cancelOrder(order) {
      if (!window.confirm('确定取消订单 ' + order.orderNo + ' 吗？取消后库存将返还。')) return;
      const result = await api('/order/api/cancel', { orderId: order.id });
      if (result.code === 200) {
        toast.show('订单已取消');
        window.location.reload();
      }
    },

    /**
     * 确认收货（仅待收货订单，订单完成）
     * @param {object} order 订单对象
     */
    async confirmReceive(order) {
      if (!window.confirm('确认已收到商品？确认后订单完成。')) return;
      const result = await api('/order/api/confirm', { orderId: order.id });
      if (result.code === 200) {
        toast.show('确认收货成功，交易完成');
        window.location.reload();
      }
    },

    /**
     * 删除订单（仅已取消/已完成订单）
     * @param {object} order 订单对象
     */
    async deleteOrder(order) {
      if (!window.confirm('删除订单 ' + order.orderNo + ' 后不可恢复，确定删除？')) return;
      const result = await api('/order/api/delete', { orderId: order.id });
      if (result.code === 200) {
        toast.show('订单已删除');
        window.location.reload();
      }
    },

    /**
     * 再来一单（订单商品重新加入购物车，失效商品自动跳过）
     * @param {object} order 订单对象
     */
    async rebuy(order) {
      const result = await api('/order/api/rebuy', { orderId: order.id });
      if (result.code === 200) {
        const added = result.data.added || 0;
        const skipped = result.data.skipped || 0;
        if (added > 0 && skipped === 0) {
          toast.show('已加入购物车 ' + added + ' 件商品');
        } else if (added > 0) {
          toast.show('已加入 ' + added + ' 件，' + skipped + ' 件商品已失效或缺货');
        } else {
          toast.show('订单内商品均已失效或缺货', 'error');
        }
        window.location.href = '/cart';
      }
    },

    /**
     * 打开退货申请弹层
     * @param {object} order 订单对象
     */
    openReturn(order) {
      this.returnForm = {
        orderId: order.id,
        orderNo: order.orderNo,
        reasonType: '质量问题',
        detail: '',
        evidence: ''
      };
      this.returnModal = true;
    },

    /**
     * 上传退货凭证图片
     * @param {Event} e 文件选择事件
     */
    async onEvidenceUpload(e) {
      const file = e.target.files && e.target.files[0];
      e.target.value = '';
      if (!file) return;
      const result = await uploadFile('/merchant/upload', file);
      if (result.code === 200) {
        this.returnForm.evidence = result.data;
        toast.show('凭证上传成功');
      } else {
        toast.show(result.message || '凭证上传失败', 'error');
      }
    },

    /**
     * 提交退货退款申请（原因 + 凭证）
     */
    async submitReturn() {
      // 拼接退货原因：预设类型 + 补充说明（后端校验 5~200 字）
      const reason = this.returnForm.detail.trim()
        ? this.returnForm.reasonType + '：' + this.returnForm.detail.trim()
        : this.returnForm.reasonType + '，申请退货退款';
      if (reason.length < 5 || reason.length > 200) {
        toast.show('退货原因长度须在 5~200 个字符之间', 'error');
        return;
      }
      this.returnSubmitting = true;
      const result = await api('/api/return/apply', {
        orderId: this.returnForm.orderId,
        reason: reason,
        evidence: this.returnForm.evidence
      });
      this.returnSubmitting = false;
      if (result.code === 200) {
        this.returnModal = false;
        toast.show('退货申请已提交，请等待流水管理员审核');
      }
    },

    /**
     * 时间格式化（ISO -> yyyy-MM-dd HH:mm）
     * @param {string} iso ISO 时间串
     * @returns {string}
     */
    fmtTime(iso) {
      return (iso || '').replace('T', ' ').substring(0, 16);
    },
    /**
     * 计算明细行小计
     * @param {object} it 订单明细
     * @returns {string}
     */
    subtotal(it) {
      return money(Number(it.price) * it.count);
    }
  }
});
