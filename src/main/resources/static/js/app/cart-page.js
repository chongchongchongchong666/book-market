/* ============================================================
   cart-page.js · 购物车页逻辑
   职责：列表渲染、勾选（单选/全选）、数量修改、删除（单条/批量）、
        金额合计、收货信息结算、提交订单
   数据流：服务端为唯一事实源，操作成功后局部刷新（无整页 reload）
   ============================================================ */
import { bootstrap } from './boot.js';
import { api, apiGet, money } from './api.js';
import { toast } from './store.js';
import { refreshCartBadge } from './cart.js';

bootstrap({
  data() {
    return {
      items: this.$boot.pageData.cartItems || [],   // 购物车行（含商品快照）
      showSettle: false,                            // 收货信息面板开关
      submitting: false,                            // 提交中防重复点击
      receiver: { name: '', phone: '', address: '' },// 收货信息
      addresses: [],                                // 地址簿快选列表（登录用户）
      pickedAddrId: null,                           // 当前选中的地址ID（高亮）
      addrLoaded: false                             // 地址是否已加载（避免重复请求）
    };
  },
  computed: {
    /** 勾选中的行 */
    checkedItems() {
      return this.items.filter(it => it.checked === 1 && it.goodsStatus === 1);
    },
    /** 已选本数 */
    checkedCount() {
      return this.checkedItems.length;
    },
    /** 合计金额（前端预估展示，最终以后端计算为准） */
    totalAmount() {
      return this.checkedItems.reduce((sum, it) => sum + Number(it.price) * it.count, 0);
    },
    /** 全选状态（仅统计可结算商品） */
    allChecked() {
      const valid = this.items.filter(it => it.goodsStatus === 1);
      return valid.length > 0 && valid.every(it => it.checked === 1);
    }
  },
  methods: {
    money,

    /**
     * 单项勾选切换 -> 同步服务端
     *
     * <p>乐观更新 + 失败回滚，保证 UI 与服务端勾选状态始终一致。</p>
     *
     * @param {object} item 购物车行
     */
    async toggleItem(item) {
      const old = item.checked;
      item.checked = old === 1 ? 0 : 1;
      const result = await api('/cart/api/check', { cartItemId: item.cartItemId, checked: item.checked === 1 });
      if (result.code !== 200) {
        item.checked = old;
      }
    },

    /**
     * 全选/取消全选 -> 一次批量请求同步服务端
     *
     * <p>原实现逐条 await /cart/api/check，10 件商品即 10 次串行往返，
     * 用户点全选后要等 1~2 秒才看到合计更新。现改为单次批量请求。</p>
     */
    async toggleAll() {
      const target = this.allChecked ? 0 : 1;
      const validItems = this.items.filter(it => it.goodsStatus === 1);
      if (validItems.length === 0) return;
      // 乐观更新：先改本地状态，失败时整体回滚
      validItems.forEach(it => { it.checked = target; });
      const result = await api('/cart/api/check-batch', {
        cartItemIds: validItems.map(it => it.cartItemId),
        checked: target === 1
      });
      if (result.code !== 200) {
        // 同步失败：恢复原状态，避免 UI 与服务端不一致
        validItems.forEach(it => { it.checked = target === 1 ? 0 : 1; });
      }
    },

    /**
     * 修改数量 -> 服务端校验（库存上限）后局部更新小计
     *
     * <p>失败必须回滚：el-input-number 的内部显示值在 emit 后已改变，
     * 若服务端拒绝（如库存不足）而父组件不回写，输入框会显示一个
     * 服务端并不存在的数量，用户以为改成功了。</p>
     *
     * @param {object} item 购物车行
     * @param {number} val  新数量
     */
    async changeCount(item, val) {
      const old = item.count;
      item.count = val;                       // 先回写，让步进器显示受控值
      const result = await api('/cart/api/update', { cartItemId: item.cartItemId, count: val });
      if (result.code !== 200) {
        item.count = old;                     // 失败回滚到服务端真实数量
      }
    },

    /**
     * 删除单条（确认后移除）
     * @param {object} item 购物车行
     */
    async removeItem(item) {
      if (!confirm('确定将「' + item.name + '」移出购物车吗？')) return;
      const result = await api('/cart/api/delete', { cartItemIds: [item.cartItemId] });
      if (result.code === 200) {
        this.items = this.items.filter(it => it.cartItemId !== item.cartItemId);
        toast.show('删除成功');
        refreshCartBadge();
      }
    },

    /**
     * 批量删除勾选商品
     */
    async removeChecked() {
      const ids = this.items.filter(it => it.checked === 1).map(it => it.cartItemId);
      if (ids.length === 0) { toast.show('请先勾选要删除的商品', 'error'); return; }
      if (!confirm('确定删除选中的 ' + ids.length + ' 件商品吗？')) return;
      const result = await api('/cart/api/delete', { cartItemIds: ids });
      if (result.code === 200) {
        this.items = this.items.filter(it => !ids.includes(it.cartItemId));
        toast.show('删除成功');
        refreshCartBadge();
      }
    },

    /**
     * 地址簿快选：点击常用地址一键填入收货信息
     * @param {object} a 地址对象
     */
    pickAddress(a) {
      this.receiver.name = a.receiverName;
      this.receiver.phone = a.receiverPhone;
      this.receiver.address = a.receiverAddress;
      this.pickedAddrId = a.id;
    },

    /**
     * 打开结算面板（至少勾选一项可结算商品）
     */
    openSettle() {
      if (this.checkedCount === 0) { toast.show('请先勾选要结算的商品', 'error'); return; }
      this.showSettle = true;
      // 地址簿快选：首次打开结算面板时加载（登录用户）
      if (!this.addrLoaded) {
        this.addrLoaded = true;
        apiGet('/user/address/api/list').then((res) => {
          if (res.code === 200 && res.data) {
            this.addresses = res.data;
            // 有默认地址时自动填入，省去手填
            const def = this.addresses.find((a) => a.isDefault === 1);
            if (def) this.pickAddress(def);
          }
        }).catch(() => { /* 地址簿加载失败不影响手填下单 */ });
      }
      this.$nextTick(() => {
        const panel = document.getElementById('settlePanel');
        if (panel) panel.scrollIntoView({ behavior: 'smooth', block: 'center' });
      });
    },

    /**
     * 提交订单：仅传勾选的购物车ID + 收货信息，金额由后端计算
     */
    async submitOrder() {
      const name = (this.receiver.name || '').trim();
      if (name.length < 2 || name.length > 15) {
        toast.show('收货人姓名须为 2~15 个字符', 'error');
        return;
      }
      this.submitting = true;
      try {
        const result = await api('/order/submit', {
          cartItemIds: this.checkedItems.map(it => it.cartItemId),
          receiverName: name,
          receiverPhone: (this.receiver.phone || '').trim(),
          receiverAddress: (this.receiver.address || '').trim()
        });
        if (result.code === 200) {
          toast.show('下单成功！库存已同步扣减');
          setTimeout(() => { window.location.href = '/order/list'; }, 800);
        }
      } finally {
        this.submitting = false;
      }
    }
  }
});
