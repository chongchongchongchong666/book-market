/* ============================================================
   pay.js · 微信风格模拟支付收银台逻辑
   链路：create（建单）-> 确认（6位密码）-> confirm（模拟支付+回调）
        -> 状态机 UNPAID -> PAID -> 订单联动 -> 结果页
   演示支付密码：123456
   ============================================================ */
import { bootstrap } from './boot.js';
import { api, apiGet, money } from './api.js';
import { toast } from './store.js';

bootstrap({
  data() {
    return {
      orderId: this.$boot.pageData.orderId || 0,
      pay: { payNo: '', orderNo: '', amount: 0, payStatus: 'UNPAID', notifyCount: 0 },
      payType: 'WECHAT',                 // 支付方式：WECHAT / BALANCE
      stage: 'checkout',                 // checkout/paying/success/failed
      passwordVisible: false,            // 密码弹层开关
      password: '',                      // 已输入密码位
      passwordError: '',                 // 密码错误提示
      failReason: '',                    // 失败原因
      keys: ['1', '2', '3', '4', '5', '6', '7', '8', '9']   // 数字键盘（0/删除单独渲染）
    };
  },
  computed: {
    /** 金额展示文本 */
    amountText() {
      return money(this.pay.amount);
    },
    /** 支付方式中文 */
    payTypeText() {
      return this.payType === 'WECHAT' ? '微信支付' : '余额支付';
    }
  },
  methods: {
    /**
     * 初始化：创建/获取支付单
     */
    async initPay() {
      const result = await api('/api/pay/create', { orderId: this.orderId }, { silent401: true });
      if (result.code === 200) {
        this.pay = result.data;
      } else if (result.code === 401) {
        toast.show('请先登录后再支付');
        setTimeout(() => { window.location.href = '/login'; }, 900);
      } else if (result.code === 404) {
        this.failReason = result.message || '订单不存在';
        this.stage = 'failed';
      } else if (result.code === 400 && (result.message || '').includes('已支付')) {
        // 已支付订单：信息态提示（而非失败态）
        this.failReason = '该订单已完成支付，无需重复支付';
        this.stage = 'info';
      } else {
        // 已支付订单等业务提示
        this.failReason = result.message || '无法发起支付';
        this.stage = 'failed';
      }
    },

    /** 打开支付密码弹层 */
    openPassword() {
      this.password = '';
      this.passwordError = '';
      this.passwordVisible = true;
    },

    /** 关闭支付密码弹层 */
    closePassword() {
      this.passwordVisible = false;
    },

    /**
     * 数字键盘输入（6 位自动提交）
     * @param {string} key 按键值（数字 / DEL）
     */
    async pressKey(key) {
      this.passwordError = '';
      if (key === 'DEL') {
        this.password = this.password.slice(0, -1);
        return;
      }
      if (this.password.length >= 6) return;
      this.password += key;
      // 输满 6 位自动触发支付
      if (this.password.length === 6) {
        await this.doPay();
      }
    },

    /**
     * 发起支付：调模拟支付接口（含回调处理与订单状态更新）
     */
    async doPay() {
      this.passwordVisible = false;
      this.stage = 'paying';
      // 模拟支付渠道处理耗时
      await new Promise(r => setTimeout(r, 900));
      const result = await api('/api/pay/confirm', {
        payNo: this.pay.payNo,
        payPassword: this.password,
        payType: this.payType
      }, { silent401: true });
      if (result.code === 200 && result.data.payStatus === 'PAID') {
        this.pay = result.data;
        this.stage = 'success';
      } else if (result.code === 400) {
        // 密码错误等：回到收银台重新输入
        this.stage = 'checkout';
        this.password = '';
        this.passwordError = result.message || '支付密码错误，请重试';
        this.passwordVisible = true;
      } else {
        this.failReason = result.message || '支付失败，请稍后重试';
        this.stage = 'failed';
      }
    },

    /**
     * 完成支付：回订单列表查看
     */
    finish() {
      window.location.href = '/order/list';
    },

    /**
     * 前往订单列表（信息态/失败态统一出口）
     */
    goOrders() {
      window.location.href = '/order/list';
    }
  },
  async mounted() {
    await this.initPay();
  }
});
