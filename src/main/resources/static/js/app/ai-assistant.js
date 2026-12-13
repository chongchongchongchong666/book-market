/* ============================================================
   ai-assistant.js · 全站 AI 书卷助手（悬浮对话机器人）
   能力：对话式导航（网页导航 Agent）/ 找书检索（索引 Agent）
        / 图书客观评价（书评 Agent）
   形态：右下角悬浮球 + 可拖动聊天面板，全站任意页面可用
   ============================================================ */
(function () {
  /**
   * 轮询等待 Vue 运行时加载完成后挂载（独立于页面应用的迷你应用）
   */
  function mountWhenReady() {
    if (!window.Vue) {
      setTimeout(mountWhenReady, 50);
      return;
    }
    mount();
  }

  /**
   * 挂载 AI 助手应用到 #aiAssistantMount
   */
  function mount() {
    const el = document.getElementById('aiAssistantMount');
    if (!el) return;

    Vue.createApp({
      data() {
        return {
          open: false,            // 面板展开开关
          sending: false,         // 发送中标志
          input: '',              // 输入框内容
          messages: [             // 消息流（role: user / ai）
            {
              role: 'ai',
              text: '你好，我是 AI 书卷助手，可以帮你：\n· 找书（如「有没有计算机的书」）\n· 图书评价（如「评价一下活着」）\n· 快速导航（如「打开商家后台」）',
              links: []
            }
          ]
        };
      },
      methods: {
        /**
         * 发送消息给 AI Agent 并渲染回复
         */
        async send(text) {
          const content = (text || this.input || '').trim();
          if (!content || this.sending) return;
          this.input = '';
          this.messages.push({ role: 'user', text: content });
          this.sending = true;
          this.scrollToBottom();
          try {
            const resp = await fetch('/api/ai/chat', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json;charset=UTF-8', 'X-Requested-With': 'XMLHttpRequest' },
              body: JSON.stringify({ message: content })
            });
            const result = await resp.json();
            const d = result.code === 200 ? result.data : { text: '抱歉，我暂时无法回答，请稍后重试。' };
            this.messages.push({
              role: 'ai',
              text: d.text || '',
              goods: d.goods || [],
              links: d.links || []
            });
          } catch (e) {
            this.messages.push({ role: 'ai', text: '网络异常，请稍后重试。', links: [] });
          }
          this.sending = false;
          this.scrollToBottom();
        },

        /**
         * 快捷指令点击
         * @param {string} text 指令文本
         */
        quick(text) {
          this.send(text);
        },

        /**
         * 消息流滚动到底部（新消息可见）
         */
        scrollToBottom() {
          this.$nextTick(() => {
            const box = this.$refs.msgBox;
            if (box) box.scrollTop = box.scrollHeight;
          });
        },

        /**
         * 金额格式化
         * @param {number} v 金额
         * @returns {string}
         */
        money(v) {
          return Number(v || 0).toFixed(2);
        }
      },
      template: `
      <div class="ai-fab-wrap">
        <!-- 悬浮球 -->
        <button class="ai-fab" @click="open = !open" :title="open ? '收起助手' : 'AI 书卷助手'">
          {{ open ? '✕' : 'AI' }}
        </button>
        <!-- 聊天面板 -->
        <div class="ai-panel" v-show="open">
          <div class="ai-panel-head">
            <span class="ai-panel-title">AI 书卷助手</span>
            <span class="ai-panel-sub">找书 · 评价 · 导航</span>
          </div>
          <!-- 消息流 -->
          <div class="ai-msgs" ref="msgBox">
            <div v-for="(m, i) in messages" :key="i" class="ai-msg" :class="m.role">
              <div class="ai-bubble" style="white-space:pre-wrap">{{ m.text }}</div>
              <!-- 图书卡片 -->
              <div class="ai-cards" v-if="m.goods && m.goods.length">
                <a class="ai-card" v-for="g in m.goods" :key="g.id" :href="g.url">
                  <img class="ai-card-cover" :src="g.coverImage" alt="封面">
                  <div class="ai-card-info">
                    <div class="ai-card-name">{{ g.name }}</div>
                    <div class="ai-card-meta">{{ g.author }} · ¥{{ money(g.price) }}</div>
                  </div>
                </a>
              </div>
              <!-- 导航链接 -->
              <div class="ai-links" v-if="m.links && m.links.length">
                <a class="ai-link-btn" v-for="(l, j) in m.links" :key="j" :href="l.url">↗ {{ l.label }}</a>
              </div>
            </div>
            <!-- 发送中提示 -->
            <div class="ai-msg ai" v-if="sending">
              <div class="ai-bai ai-bubble">思考中…</div>
            </div>
          </div>
          <!-- 快捷指令 -->
          <div class="ai-quick">
            <button class="ai-quick-btn" @click="quick('有没有计算机相关的书')">找计算机书</button>
            <button class="ai-quick-btn" @click="quick('评价一下活着')">AI 书评</button>
            <button class="ai-quick-btn" @click="quick('打开商家后台')">去商家后台</button>
          </div>
          <!-- 输入区 -->
          <div class="ai-input-row">
            <input class="ai-input" v-model="input" placeholder="找书 / 评价 / 导航，直接说…"
                   @keyup.enter="send()">
            <button class="ai-send" @click="send()" :disabled="sending">发送</button>
          </div>
        </div>
      </div>`
    }).mount(el);
  }

  // 入口：等待 Vue 就绪后挂载
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', mountWhenReady);
  } else {
    mountWhenReady();
  }
})();
