/**
 * generate-sample-pdf.js · 演示 PDF 生成脚本（开发工具，零依赖）
 * 生成 4 页英文书摘样例 PDF（手写 PDF 1.4 语法，精确计算 xref 偏移）
 * 用法：node tools/generate-sample-pdf.js
 */
const fs = require('fs');
const path = require('path');

/** 页面内容定义（每页：标题 + 多行正文） */
const pages = [
  {
    title: 'Pride and Prejudice - Excerpt',
    lines: [
      'It is a truth universally acknowledged, that a single man',
      'in possession of a good fortune, must be in want of a wife.',
      '',
      'However little known the feelings or views of such a man',
      'may be on his first entering a neighbourhood, this truth is',
      'so well fixed in the minds of the surrounding families,',
      'that he is considered as the rightful property of some one',
      'or other of their daughters.',
      '',
      'Sample e-book preview file for Campus Book Market.'
    ]
  },
  {
    title: 'Chapter I (continued)',
    lines: [
      '"My dear Mr. Bennet," said his lady to him one day,',
      '"have you heard that Netherfield Park is let at last?"',
      '',
      'Mr. Bennet replied that he had not.',
      '',
      '"But it is," returned she; "for Mrs. Long has just been',
      'here, and she told me all about it."',
      '',
      'Mr. Bennet made no answer.',
      '',
      '"Do not you want to know who has taken it?" cried his',
      'wife impatiently.',
      '',
      '"You want to tell me, and I have no objection to hearing it."'
    ]
  },
  {
    title: 'Reading Sample - Page 3',
    lines: [
      'This is the third page of the sample document.',
      '',
      'Features demonstrated by this file:',
      '  1. Multi-page rendering with page navigation',
      '  2. Zoom in / zoom out / fit width',
      '  3. Progress jump via page input and slider',
      '  4. Outline / table of contents navigation',
      '',
      'Upload any PDF (including Chinese books) through the',
      'merchant console and enjoy full-fidelity preview.'
    ]
  },
  {
    title: 'The End',
    lines: [
      'Thank you for previewing.',
      '',
      'Campus Book Market - Second-hand Books',
      'Preview engine: PDF.js (local vendor, no CDN)',
      '',
      'Supports PC and mobile responsive viewing.'
    ]
  }
];

/**
 * 构建单页内容流（Helvetica 文本绘制指令）
 * @param {object} page 页面内容
 * @returns {string} PDF 流内容
 */
function buildContentStream(page) {
  let y = 750;
  const esc = s => s.replace(/\\/g, '\\\\').replace(/\(/g, '\\(').replace(/\)/g, '\\)');
  let stream = 'BT /F2 18 Tf 72 ' + y + ' Td (' + esc(page.title) + ') Tj ET\n';
  y -= 40;
  for (const line of page.lines) {
    y -= 20;
    if (line === '') { continue; }
    stream += 'BT /F1 12 Tf 72 ' + y + ' Td (' + esc(line) + ') Tj ET\n';
  }
  return stream;
}

/** 生成各页内容流 */
const contentStreams = pages.map(buildContentStream);

/** 组装 PDF 对象（1=catalog 2=pages 3-6=page 7-10=content 11-12=font 13=outline 14-17=书签） */
const objs = [];
objs.push('<< /Type /Catalog /Pages 2 0 R /Outlines 13 0 R >>');
objs.push('<< /Type /Pages /Kids [3 0 R 4 0 R 5 0 R 6 0 R] /Count 4 >>');
for (let i = 0; i < 4; i++) {
  objs.push('<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] ' +
    '/Resources << /Font << /F1 11 0 R /F2 12 0 R >> >> /Contents ' + (7 + i) + ' 0 R >>');
}
for (const s of contentStreams) {
  objs.push('<< /Length ' + s.length + ' >>\nstream\n' + s + 'endstream');
}
objs.push('<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>');
objs.push('<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>');
// 13: 目录根（4 个章节书签，Dest 指向各页 —— 供目录导航演示）
objs.push('<< /Type /Outlines /First 14 0 R /Last 17 0 R /Count 4 >>');
const bookmarkTitles = pages.map(p => p.title.replace(/([()\\])/g, '\\$1'));
for (let i = 0; i < 4; i++) {
  const n = 14 + i;
  const prev = i > 0 ? ' /Prev ' + (n - 1) + ' 0 R' : '';
  const next = i < 3 ? ' /Next ' + (n + 1) + ' 0 R' : '';
  objs.push('<< /Title (' + bookmarkTitles[i] + ') /Parent 13 0 R' + prev + next +
    ' /Dest [' + (3 + i) + ' 0 R /XYZ null null null] >>');
}

/** 逐对象写入并记录偏移量（xref 精确定位） */
let pdf = '%PDF-1.4\n';
const offsets = [];
objs.forEach((body, idx) => {
  offsets.push(pdf.length);
  pdf += (idx + 1) + ' 0 obj\n' + body + '\nendobj\n';
});

/** xref 表 + trailer */
const xrefStart = pdf.length;
pdf += 'xref\n0 ' + (objs.length + 1) + '\n0000000000 65535 f \n';
for (const off of offsets) {
  pdf += String(off).padStart(10, '0') + ' 00000 n \n';
}
pdf += 'trailer\n<< /Size ' + (objs.length + 1) + ' /Root 1 0 R >>\nstartxref\n' + xrefStart + '\n%%EOF';

/** 写出文件 */
const out = path.join(__dirname, '..', 'src', 'main', 'resources', 'static', 'pdf', 'sample-book.pdf');
fs.mkdirSync(path.dirname(out), { recursive: true });
fs.writeFileSync(out, pdf, 'latin1');
console.log('generated: ' + out + ' (' + pdf.length + ' bytes, 4 pages)');
