/* ============================================================
   user-space.js · 个人用户端六页统一逻辑（Vue3 页面应用集合）
   覆盖页面：个人中心 / 收货地址 / 收藏夹 / 浏览历史 / 消息中心 / 意见反馈
   分发方式：读取 <body data-page="..."> 标识，挂载对应的页面应用
   依赖：boot.js（Vue 挂载）· api.js（统一请求层）· store.js（toast 提示）
   ============================================================ */
import { bootstrap } from './boot.js';
import { api, apiGet, money } from './api.js';
import { toast } from './store.js';

/* ---------- 一、公共配置与工具函数 ---------- */

/**
 * 个人中心二级导航配置（六个入口，key 与各页 data-page 一一对应）
 */
const USER_NAVS = [
  { key: 'center', href: '/user/center', label: '个人中心' },
  { key: 'address', href: '/user/address', label: '收货地址' },
  { key: 'favorite', href: '/user/favorite', label: '收藏夹' },
  { key: 'history', href: '/user/history', label: '浏览历史' },
  { key: 'message', href: '/user/message', label: '消息中心' },
  { key: 'feedback', href: '/user/feedback', label: '意见反馈' }
];

/**
 * 时间格式化：ISO 时间串 -> yyyy-MM-dd HH:mm
 * @param {string} iso ISO 时间串
 * @returns {string}
 */
function fmtTime(iso) {
  return String(iso || '').replace('T', ' ').substring(0, 16);
}

/**
 * 二次确认弹窗（优先 Element Plus MessageBox，缺失时降级原生 confirm）
 * @param {string} message 确认文案
 * @returns {Promise<boolean>} 用户是否点击了确定
 */
function confirmAction(message) {
  const box = window.ElementPlus && window.ElementPlus.ElMessageBox;
  if (box) {
    return box.confirm(message, '操作确认', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    }).then(() => true).catch(() => false);
  }
  // 降级方案：原生 confirm 弹窗
  return Promise.resolve(window.confirm(message));
}

/**
 * 安全读取后端分页结构 {page,pageSize,total,totalPages,list}
 * @param {object} data 后端返回的分页对象
 * @returns {{page:number,pageSize:number,total:number,totalPages:number,list:Array}}
 */
function readPage(data) {
  return {
    page: (data && data.page) || 1,
    pageSize: (data && data.pageSize) || 10,
    total: (data && data.total) || 0,
    totalPages: (data && data.totalPages) || 0,
    list: (data && data.list) || []
  };
}

/* ---------- 二、个人中心页应用（data-page="center"） ---------- */
const centerApp = {
  data() {
    const d = this.$boot.pageData || {};
    const u = d.user || {};
    return {
      navs: USER_NAVS,          // 二级导航
      activePage: 'center',     // 当前页标识（高亮用）
      user: u,                  // 服务端注入的用户信息
      overview: d.overview || {}, // 服务端注入的数据概览
      // 个人资料表单（初始值取自服务端注入的用户信息）
      profile: {
        nickname: u.nickname || '',
        email: u.email || '',
        phone: u.phone || ''
      },
      profileSaving: false, // 保存资料防连点标记
      // 修改密码表单
      pwd: { oldPassword: '', newPassword: '', confirmPassword: '' },
      pwdSaving: false // 修改密码防连点标记
    };
  },
  computed: {
    /**
     * 数据概览统计卡配置（数值来自服务端 overview 注入）
     * @returns {Array} 统计卡数组
     */
    stats() {
      const o = this.overview;
      return [
        { icon: '', label: '我的订单', value: o.orderCount || 0, href: '/order/list' },
        { icon: '', label: '我的收藏', value: o.favoriteCount || 0, href: '/user/favorite' },
        { icon: '', label: '未读消息', value: o.unreadMessageCount || 0, href: '/user/message' },
        { icon: '', label: '收货地址', value: o.addressCount || 0, href: '/user/address' }
      ];
    }
  },
  methods: {
    /**
     * 保存个人资料（昵称 / 邮箱 / 手机），成功后刷新页面数据并提示
     */
    async saveProfile() {
      if (this.profileSaving) return; // 防连点
      const nickname = (this.profile.nickname || '').trim();
      const email = (this.profile.email || '').trim();
      const phone = (this.profile.phone || '').trim();
      // 前端校验：昵称必填、邮箱与手机选填但格式要对
      if (!nickname) {
        toast.show('昵称不能为空', 'error');
        return;
      }
      if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
        toast.show('邮箱格式不正确', 'error');
        return;
      }
      if (phone && !/^\d{11}$/.test(phone)) {
        toast.show('手机号须为 11 位数字', 'error');
        return;
      }
      this.profileSaving = true;
      const result = await api('/user/api/profile', { nickname: nickname, email: email, phone: phone });
      this.profileSaving = false;
      if (result.code === 200) {
        // 用返回的最新用户信息刷新展示
        this.user = result.data || this.user;
        this.profile.nickname = this.user.nickname || '';
        this.profile.email = this.user.email || '';
        this.profile.phone = this.user.phone || '';
        toast.show('个人资料保存成功');
      }
    },

    /**
     * 修改密码（原密码 + 新密码，前端校验两次输入一致）
     */
    async changePassword() {
      if (this.pwdSaving) return; // 防连点
      const oldPassword = this.pwd.oldPassword || '';
      const newPassword = this.pwd.newPassword || '';
      const confirmPassword = this.pwd.confirmPassword || '';
      // 前端校验：三字段必填 + 两次新密码一致
      if (!oldPassword || !newPassword || !confirmPassword) {
        toast.show('请完整填写原密码、新密码与确认密码', 'error');
        return;
      }
      if (newPassword !== confirmPassword) {
        toast.show('两次输入的新密码不一致', 'error');
        return;
      }
      this.pwdSaving = true;
      const result = await api('/user/api/password', {
        oldPassword: oldPassword,
        newPassword: newPassword
      });
      this.pwdSaving = false;
      if (result.code === 200) {
        // 成功后清空表单，避免密码残留
        this.pwd = { oldPassword: '', newPassword: '', confirmPassword: '' };
        toast.show('密码修改成功，请妥善保管新密码');
      }
    }
  }
};

/* ---------- 三、收货地址页应用（data-page="address"） ---------- */
const addressApp = {
  data() {
    const d = this.$boot.pageData || {};
    return {
      navs: USER_NAVS,
      activePage: 'address',
      addresses: d.addresses || [], // 服务端注入的地址列表
      dialogVisible: false,          // 新增/编辑弹窗开关
      editing: false,                // 是否编辑模式
      saving: false,                 // 保存防连点标记
      // 地址表单（isDefault 用 1/0 与后端保持一致）
      form: { id: null, receiverName: '', receiverPhone: '', receiverAddress: '', isDefault: 0 }
    };
  },
  methods: {
    /**
     * 重新拉取地址列表（新增/编辑/删除后刷新）
     */
    async loadAddresses() {
      const result = await apiGet('/user/address/api/list');
      if (result.code === 200) {
        this.addresses = result.data || [];
      }
    },

    /**
     * 打开新增地址弹窗（含最多 20 条上限前置校验）
     */
    openAdd() {
      if (this.addresses.length >= 20) {
        toast.show('每个用户最多保存 20 个收货地址', 'error');
        return;
      }
      this.editing = false;
      this.form = { id: null, receiverName: '', receiverPhone: '', receiverAddress: '', isDefault: 0 };
      this.dialogVisible = true;
    },

    /**
     * 打开编辑地址弹窗
     * @param {object} a 地址对象
     */
    openEdit(a) {
      this.editing = true;
      this.form = {
        id: a.id,
        receiverName: a.receiverName,
        receiverPhone: a.receiverPhone,
        receiverAddress: a.receiverAddress,
        isDefault: a.isDefault
      };
      this.dialogVisible = true;
    },

    /**
     * 保存地址（有 id 走编辑、无 id 走新增，成功后刷新列表）
     */
    async saveAddress() {
      if (this.saving) return; // 防连点
      const name = (this.form.receiverName || '').trim();
      const phone = (this.form.receiverPhone || '').trim();
      const address = (this.form.receiverAddress || '').trim();
      // 字段校验：收货人 2~30 字、手机 11 位数字、地址 5~200 字
      if (name.length < 2 || name.length > 30) {
        toast.show('收货人姓名长度须在 2~30 个字符之间', 'error');
        return;
      }
      if (!/^\d{11}$/.test(phone)) {
        toast.show('手机号须为 11 位数字', 'error');
        return;
      }
      if (address.length < 5 || address.length > 200) {
        toast.show('收货地址长度须在 5~200 个字符之间', 'error');
        return;
      }
      this.saving = true;
      const result = await api('/user/address/api/save', {
        id: this.form.id,
        receiverName: name,
        receiverPhone: phone,
        receiverAddress: address,
        isDefault: this.form.isDefault ? 1 : 0
      });
      this.saving = false;
      if (result.code === 200) {
        this.dialogVisible = false;
        toast.show(this.editing ? '地址修改成功' : '地址添加成功');
        await this.loadAddresses(); // 刷新列表（默认地址唯一性由后端保证）
      }
    },

    /**
     * 删除地址（二次确认后调用删除接口并刷新列表）
     * @param {object} a 地址对象
     */
    async removeAddress(a) {
      const ok = await confirmAction('确定删除该收货地址吗？删除后不可恢复');
      if (!ok) return;
      const result = await api('/user/address/api/delete/' + a.id);
      if (result.code === 200) {
        toast.show('地址已删除');
        await this.loadAddresses();
      }
    },

    /**
     * 设为默认地址（后端会自动取消其他默认地址）
     * @param {object} a 地址对象
     */
    async setDefault(a) {
      const result = await api('/user/address/api/default/' + a.id);
      if (result.code === 200) {
        toast.show('已设为默认地址');
        await this.loadAddresses();
      }
    }
  }
};

/* ---------- 四、收藏夹页应用（data-page="favorite"） ---------- */
const favoriteApp = {
  data() {
    return {
      navs: USER_NAVS,
      activePage: 'favorite',
      page: 1,        // 当前页码
      pageSize: 12,   // 每页条数（取后端返回值覆盖）
      total: 0,       // 总条数
      totalPages: 0,  // 总页数
      list: [],       // 收藏记录 [{favoriteId,goodsId,favoriteTime,goods}]
      loading: false  // 加载中标记
    };
  },
  mounted() {
    this.load(); // 进入页面即拉取第一页收藏
  },
  methods: {
    money,
    fmtTime,

    /**
     * 拉取收藏分页列表
     */
    async load() {
      this.loading = true;
      const result = await apiGet('/user/favorite/api/list?page=' + this.page);
      this.loading = false;
      if (result.code !== 200) return;
      const p = readPage(result.data);
      this.page = p.page;
      this.pageSize = p.pageSize;
      this.total = p.total;
      this.totalPages = p.totalPages;
      this.list = p.list;
      // 当前页为空且不是第一页：回退一页再查（如删除最后一页最后一条的场景）
      if (!this.list.length && this.page > 1) {
        this.page = this.totalPages > 0 && this.totalPages < this.page ? this.totalPages : this.page - 1;
        if (this.page < 1) this.page = 1;
        await this.load();
      }
    },

    /**
     * 翻页
     * @param {number} p 目标页码
     */
    async onPageChange(p) {
      this.page = p;
      await this.load();
    },

    /**
     * 取消收藏（复用 toggle 接口，返回 favorited=false 即已取消）
     * @param {object} item 收藏记录
     */
    async cancelFavorite(item) {
      const result = await api('/user/favorite/api/toggle', { goodsId: item.goodsId });
      if (result.code === 200) {
        toast.show('已取消收藏');
        await this.load(); // 刷新列表
      }
    }
  }
};

/* ---------- 五、浏览历史页应用（data-page="history"） ---------- */
const historyApp = {
  data() {
    return {
      navs: USER_NAVS,
      activePage: 'history',
      /* ---------- 浏览历史分页 ---------- */
      page: 1,
      pageSize: 12,
      total: 0,
      totalPages: 0,
      list: [],       // [{goodsId,browseTime,goods}]
      loading: false,
      /* ---------- 搜索历史 ---------- */
      searches: [],   // [{id,keyword,searchTime}] 最多 10 条
      clearing: false,        // 清空浏览历史防连点
      clearingSearch: false   // 清空搜索历史防连点
    };
  },
  mounted() {
    // 进入页面并行拉取浏览历史与搜索历史
    this.load();
    this.loadSearches();
  },
  methods: {
    money,
    fmtTime,

    /**
     * 拉取浏览历史分页列表
     */
    async load() {
      this.loading = true;
      const result = await apiGet('/user/history/api/list?page=' + this.page);
      this.loading = false;
      if (result.code !== 200) return;
      const p = readPage(result.data);
      this.page = p.page;
      this.pageSize = p.pageSize;
      this.total = p.total;
      this.totalPages = p.totalPages;
      this.list = p.list;
    },

    /**
     * 拉取搜索历史（最多 10 条，时间倒序）
     */
    async loadSearches() {
      const result = await apiGet('/user/history/api/searches');
      if (result.code === 200) {
        this.searches = result.data || [];
      }
    },

    /**
     * 翻页
     * @param {number} p 目标页码
     */
    async onPageChange(p) {
      this.page = p;
      await this.load();
    },

    /**
     * 清空浏览历史（二次确认）
     */
    async clearBrowse() {
      const ok = await confirmAction('确定清空全部浏览历史吗？');
      if (!ok || this.clearing) return;
      this.clearing = true;
      const result = await api('/user/history/api/clear');
      this.clearing = false;
      if (result.code === 200) {
        toast.show('浏览历史已清空');
        this.page = 1;
        await this.load();
      }
    },

    /**
     * 删除单条搜索历史
     * @param {string} keyword 搜索关键词
     */
    async removeSearch(keyword) {
      const result = await api('/user/history/api/search/delete', { keyword: keyword });
      if (result.code === 200) {
        toast.show('已删除该搜索记录');
        await this.loadSearches();
      }
    },

    /**
     * 清空搜索历史（二次确认）
     */
    async clearSearches() {
      const ok = await confirmAction('确定清空全部搜索历史吗？');
      if (!ok || this.clearingSearch) return;
      this.clearingSearch = true;
      const result = await api('/user/history/api/clear-searches');
      this.clearingSearch = false;
      if (result.code === 200) {
        toast.show('搜索历史已清空');
        await this.loadSearches();
      }
    },

    /**
     * 拼接搜索结果页链接（关键词需转义）
     * @param {string} keyword 搜索关键词
     * @returns {string}
     */
    searchUrl(keyword) {
      return '/goods/list?keyword=' + encodeURIComponent(keyword || '');
    }
  }
};

/* ---------- 六、消息中心页应用（data-page="message"） ---------- */
const messageApp = {
  data() {
    return {
      navs: USER_NAVS,
      activePage: 'message',
      unreadOnly: false, // 是否仅看未读
      page: 1,
      pageSize: 10,
      total: 0,
      totalPages: 0,
      list: [],       // [{id,title,content,type,typeText,isRead,relateId,createTime}]
      loading: false,
      readingAll: false // 全部已读防连点
    };
  },
  mounted() {
    this.load(); // 进入页面拉取第一页消息
  },
  methods: {
    fmtTime,

    /**
     * 判断消息是否未读（isRead 为 0/false 均视为未读）
     * @param {object} m 消息对象
     * @returns {boolean}
     */
    isUnread(m) {
      return !m.isRead;
    },

    /**
     * 拉取消息分页列表
     */
    async load() {
      this.loading = true;
      const result = await apiGet('/user/message/api/list?page=' + this.page + '&unreadOnly=' + this.unreadOnly);
      this.loading = false;
      if (result.code !== 200) return;
      const p = readPage(result.data);
      this.page = p.page;
      this.pageSize = p.pageSize;
      this.total = p.total;
      this.totalPages = p.totalPages;
      this.list = p.list;
    },

    /**
     * 切换筛选（全部 / 仅看未读），切回第一页重新加载
     * @param {boolean} flag 是否仅看未读
     */
    async switchFilter(flag) {
      if (this.unreadOnly === flag) return;
      this.unreadOnly = flag;
      this.page = 1;
      await this.load();
    },

    /**
     * 翻页
     * @param {number} p 目标页码
     */
    async onPageChange(p) {
      this.page = p;
      await this.load();
    },

    /**
     * 点击整条消息 -> 标记已读（本地状态即时更新，无需整页刷新）
     * @param {object} m 消息对象
     */
    async markRead(m) {
      if (!this.isUnread(m)) return; // 已读消息无需重复请求
      const result = await api('/user/message/api/read', { id: m.id });
      if (result.code === 200) {
        m.isRead = true; // 本地置为已读，红点即时消失
      }
    },

    /**
     * 一键全部已读
     */
    async readAll() {
      if (this.readingAll) return; // 防连点
      this.readingAll = true;
      const result = await api('/user/message/api/read-all');
      this.readingAll = false;
      if (result.code === 200) {
        toast.show('已将全部消息标记为已读');
        // 本地即时更新所有消息为已读
        this.list.forEach(m => { m.isRead = true; });
      }
    }
  }
};

/* ---------- 七、意见反馈页应用（data-page="feedback"） ---------- */
const feedbackApp = {
  data() {
    const d = this.$boot.pageData || {};
    return {
      navs: USER_NAVS,
      activePage: 'feedback',
      feedbacks: d.feedbacks || [], // 服务端注入的反馈列表（仅本人，数据权限隔离）
      // 反馈分类候选（与后端 category 枚举对齐）
      categories: [
        { value: 'SUGGEST', label: '功能建议' },
        { value: 'BUG', label: '问题反馈' },
        { value: 'GOODS', label: '商品问题' },
        { value: 'SERVICE', label: '服务体验' },
        { value: 'OTHER', label: '其他' }
      ],
      // 反馈表单（category 分类 / content 必填 10~500 字 / contact 选填 ≤50 字）
      form: { category: 'SUGGEST', content: '', contact: '' },
      submitting: false // 提交防连点标记
    };
  },
  computed: {
    /**
     * 当前反馈内容字数（驱动表单字数统计展示）
     * @returns {number}
     */
    contentLen() {
      return (this.form.content || '').length;
    }
  },
  methods: {
    fmtTime,

    /**
     * 反馈状态标签配色（待审批=橙 / 审批通过=绿 / 审批驳回=红）
     * @param {object} f 反馈对象
     * @returns {string} el-tag 的 type
     */
    statusType(f) {
      if (f.status === 'APPROVED') return 'success';
      if (f.status === 'REJECTED') return 'danger';
      return 'warning';
    },

    /**
     * 重新拉取我的反馈列表（提交后刷新，保证状态最新）
     */
    async load() {
      const result = await apiGet('/user/feedback/api/list');
      if (result.code === 200) {
        this.feedbacks = result.data || [];
      }
    },

    /**
     * 提交意见反馈（成功后清空表单并刷新列表；三类管理员会收到站内消息）
     */
    async submit() {
      if (this.submitting) return; // 防连点
      const content = (this.form.content || '').trim();
      const contact = (this.form.contact || '').trim();
      // 字段校验：内容 10~500 字必填、联系方式 ≤50 字选填
      if (content.length < 10 || content.length > 500) {
        toast.show('反馈内容长度须在 10~500 个字符之间', 'error');
        return;
      }
      if (contact.length > 50) {
        toast.show('联系方式不能超过 50 个字符', 'error');
        return;
      }
      this.submitting = true;
      const result = await api('/user/feedback/api/submit', {
        category: this.form.category, content: content, contact: contact
      });
      this.submitting = false;
      if (result.code === 200) {
        toast.show('感谢你的反馈，我们会尽快处理');
        this.form = { category: 'SUGGEST', content: '', contact: '' }; // 清空表单
        await this.load(); // 刷新反馈列表
      }
    }
  }
};

/* ---------- 八、按 body[data-page] 分发初始化 ---------- */

/** 页面标识 -> Vue 页面应用映射表 */
const PAGE_APPS = {
  center: centerApp,
  address: addressApp,
  favorite: favoriteApp,
  history: historyApp,
  message: messageApp,
  feedback: feedbackApp
};

/**
 * 启动入口：读取 <body data-page="..."> 并挂载对应页面应用
 */
function startUserSpace() {
  const page = document.body.getAttribute('data-page') || '';
  const pageApp = PAGE_APPS[page];
  if (!pageApp) {
    console.warn('[user-space] 未知的页面标识：' + page + '，未挂载任何页面应用');
    return;
  }
  bootstrap(pageApp);
}

startUserSpace();
