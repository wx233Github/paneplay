const { chromium } = require('playwright');
const fs = require('fs');

const BASE = process.env.MD3_BASE || 'http://127.0.0.1:4173/md3-preview.html';
const OUT = process.env.MD3_OUT || '/tmp/proto-shots';
fs.mkdirSync(OUT, { recursive: true });

/** 在页面内跑的诊断：溢出、触控目标、字号、导航显隐 */
function diagnose() {
  const shell = document.querySelector('.app-shell');
  const docOverflow = document.documentElement.scrollWidth - document.documentElement.clientWidth;

  const overflowing = [];
  /** 祖先里有 overflow:hidden 就不算越界（同画布的 frame 是故意 scale 后被父级裁掉的） */
  const clippedByAncestor = el => {
    for (let p = el.parentElement; p; p = p.parentElement) {
      const o = getComputedStyle(p).overflow;
      if (o === 'hidden' || o === 'clip' || o === 'auto' || o === 'scroll') return true;
    }
    return false;
  };
  document.querySelectorAll('.app-shell *').forEach(el => {
    const r = el.getBoundingClientRect();
    if (r.width === 0 || r.height === 0) return;
    if ((r.right > innerWidth + 1 || r.left < -1) && !clippedByAncestor(el)) {
      overflowing.push({ sel: el.className || el.tagName, right: Math.round(r.right), left: Math.round(r.left) });
    }
    // 文本被容器裁掉（排除刻意 ellipsis 的元素）
    if (el.scrollWidth > el.clientWidth + 2 && getComputedStyle(el).textOverflow !== 'ellipsis' && el.children.length === 0) {
      overflowing.push({ sel: el.className || el.tagName, clipped: `${el.scrollWidth}>${el.clientWidth}` });
    }
  });

  // 触控目标：含伪元素扩展后的有效命中区
  const small = [];
  document.querySelectorAll('button, input[type=range], select').forEach(el => {
    const r = el.getBoundingClientRect();
    if (r.width === 0 || r.height === 0) return;
    const before = getComputedStyle(el, '::before');
    const after = getComputedStyle(el, '::after');
    let h = r.height, w = r.width;
    for (const pseudo of [before, after]) {
      if (pseudo.content === 'none' || pseudo.position !== 'absolute') continue;
      const invT = parseFloat(pseudo.top) || 0, invB = parseFloat(pseudo.bottom) || 0;
      const invL = parseFloat(pseudo.left) || 0, invR = parseFloat(pseudo.right) || 0;
      if (invT < 0) h += Math.abs(invT);
      if (invB < 0) h += Math.abs(invB);
      if (invL < 0) w += Math.abs(invL);
      if (invR < 0) w += Math.abs(invR);
    }
    /* 进度条只审高度：它是水平滑块，宽度由容器拉满 */
    if (el.matches('input[type=range]')) { if (h < 47.5) small.push({ sel: el.className || 'range', w: Math.round(w), h: Math.round(h) }); return; }
    if (h < 47.5 || w < 47.5) {
      small.push({ sel: (el.className || el.tagName) + (el.dataset.action ? `[${el.dataset.action}]` : ''), w: Math.round(w), h: Math.round(h) });
    }
  });

  const tiny = [];
  document.querySelectorAll('.app-shell *').forEach(el => {
    if (el.children.length || !el.textContent.trim()) return;
    const fs2 = parseFloat(getComputedStyle(el).fontSize);
    if (fs2 < 10.5) tiny.push({ sel: el.className || el.tagName, px: fs2 });
  });

  const dedupe = arr => {
    const seen = new Set();
    return arr.filter(x => { const k = JSON.stringify(x); if (seen.has(k)) return false; seen.add(k); return true; });
  };

  /*
   * tile 内覆盖层两两重叠检测：它们都是绝对定位、都不超视口，
   * 溢出和裁切检查抄不到，只能直接算矩形交集（叠字就是这么漏的）。
   */
  const overlaps = [];
  document.querySelectorAll('.video-tile').forEach(tile => {
    const layers = [...tile.querySelectorAll('.badge, .state-label, .degraded-note, .telemetry span, .replace-button, .video-controls')];
    for (let i = 0; i < layers.length; i++) {
      for (let j = i + 1; j < layers.length; j++) {
        const a = layers[i].getBoundingClientRect(), b = layers[j].getBoundingClientRect();
        if (a.width === 0 || b.width === 0) continue;
        const ox = Math.min(a.right, b.right) - Math.max(a.left, b.left);
        const oy = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top);
        if (ox > 2 && oy > 2) {
          overlaps.push({ a: layers[i].className, b: layers[j].className, ox: Math.round(ox), oy: Math.round(oy) });
        }
      }
    }
  });
  /* 同画布：轻量控制不得压任何区域的徒章，也不得跑出自己那一格 */
  const pill = document.querySelector('.canvas-light-controls');
  if (pill) {
    const p = pill.getBoundingClientRect();
    document.querySelectorAll('.canvas-zone .badge').forEach(b => {
      const r = b.getBoundingClientRect();
      const ox = Math.min(p.right, r.right) - Math.max(p.left, r.left);
      const oy = Math.min(p.bottom, r.bottom) - Math.max(p.top, r.top);
      if (ox > 2 && oy > 2) overlaps.push({ a: 'canvas-light-controls', b: 'zone badge', ox: Math.round(ox), oy: Math.round(oy) });
    });
    const sel = document.querySelector('.canvas-zone.selected');
    if (sel) {
      const z = sel.getBoundingClientRect();
      if (p.left < z.left - 2 || p.right > z.right + 2 || p.bottom > z.bottom + 2 || p.top < z.top - 2) {
        overlaps.push({ a: 'pill 跑出选中区', pill: `${Math.round(p.left)}~${Math.round(p.right)}`, zone: `${Math.round(z.left)}~${Math.round(z.right)}` });
      }
    }
  }

  return {
    theme: document.documentElement.dataset.theme,
    docOverflow,
    legacyNavigation: document.querySelectorAll('.nav-bar, .nav-rail, .status-bar').length,
    tiles: document.querySelectorAll('.video-tile').length,
    tileRatios: [...document.querySelectorAll('.video-tile')].map(t => {
      const r = t.getBoundingClientRect();
      return +(r.width / r.height).toFixed(2);
    }),
    statusBar: !!document.querySelector('.status-bar') && getComputedStyle(document.querySelector('.status-bar')).display,
    playerTopBar: document.querySelector('.page-compare .top-app-bar') ? getComputedStyle(document.querySelector('.page-compare .top-app-bar')).display : 'none',
    toolbarPosition: document.querySelector('.global-toolbar') ? getComputedStyle(document.querySelector('.global-toolbar')).flexDirection : 'none',
    topTools: (() => { const t = document.querySelector('.player-top-tools'); if (!t) return null; return { shown: getComputedStyle(t).display !== 'none', toolbarShown: !!document.querySelector('.global-toolbar') && getComputedStyle(document.querySelector('.global-toolbar')).display !== 'none' }; })(),
    overflowing: dedupe(overflowing).slice(0, 8),
    overlaps: dedupe(overlaps).slice(0, 6),
    small: dedupe(small).slice(0, 10),
    tiny: dedupe(tiny).slice(0, 5),
  };
}

const PHONE = { width: 390, height: 844 };
const NARROW = { width: 320, height: 640 };
const LAND = { width: 844, height: 390 };
const DESK = { width: 1280, height: 800 };

const cases = [
  // 手机 390：三页面 + 六种播放状态
  ['projects', 'page=projects', PHONE],
  ['compare-paused', 'page=compare&state=paused', PHONE],
  ['compare-playing', 'page=compare&state=playing', PHONE],
  ['compare-buffering', 'page=compare&state=buffering', PHONE],
  ['compare-degraded', 'page=compare&state=degraded', PHONE],
  ['compare-ended', 'page=compare&state=ended', PHONE],
  ['compare-error', 'page=compare&state=error', PHONE],
  ['inspect', 'page=inspect', PHONE],
  ['inspect-ready', 'page=inspect&analysis=ready', PHONE],
  // 同画布 + 路数
  ['canvas', 'page=compare&mode=canvas', PHONE],
  ['canvas-sel-1', 'page=compare&mode=canvas&selected=1', PHONE],
  ['canvas-selected', 'page=compare&mode=canvas&selected=2', PHONE],
  ['canvas-sel-3', 'page=compare&mode=canvas&selected=3', PHONE],
  ['canvas-sel-4', 'page=compare&mode=canvas&selected=4', PHONE],
  ['canvas-r3-sel2', 'page=compare&mode=canvas&routes=3&selected=2', PHONE],
  ['canvas-r2-sel2', 'page=compare&mode=canvas&routes=2&selected=2', PHONE],
  ['narrow-canvas-sel4', 'page=compare&mode=canvas&selected=4', NARROW],
  ['routes-2', 'page=compare&routes=2', PHONE],
  ['routes-3', 'page=compare&routes=3', PHONE],
  // §12.6 必需弹层
  ['panel-controls', 'page=compare&panel=controls', PHONE],
  ['panel-settings', 'page=compare&panel=settings', PHONE],
  ['panel-import', 'page=projects&panel=import', PHONE],
  ['popover-volume', 'page=compare&panel=volume', PHONE],
  ['popover-volume-muted', 'page=compare&panel=volume&mute=on', PHONE],
  ['popover-brightness', 'page=compare&panel=brightness', PHONE],
  ['popover-orientation', 'page=compare&panel=orientation', PHONE],
  ['menu-more', 'page=compare&panel=more', PHONE],
  ['menu-tile-more', 'page=compare&panel=tile-more', PHONE],
  ['muted-toolbar', 'page=compare&mute=on', PHONE],
  // 深色
  ['dark-compare', 'page=compare&theme=dark', PHONE],
  ['dark-projects', 'page=projects&theme=dark', PHONE],
  ['dark-inspect', 'page=inspect&theme=dark', PHONE],
  ['dark-panel', 'page=compare&panel=controls&theme=dark', PHONE],
  // 320 窄屏
  ['narrow-compare', 'page=compare', NARROW],
  ['narrow-projects', 'page=projects', NARROW],
  ['narrow-inspect', 'page=inspect', NARROW],
  ['narrow-panel', 'page=compare&panel=controls', NARROW],
  ['narrow-import', 'page=projects&panel=import', NARROW],
  // 横屏
  ['land-compare', 'page=compare', LAND],
  ['land-routes-3', 'page=compare&routes=3', LAND],
  ['land-routes-2', 'page=compare&routes=2', LAND],
  ['land-canvas', 'page=compare&mode=canvas', LAND],
  ['land-inspect', 'page=inspect', LAND],
  // 桌面
  ['desk-compare', 'page=compare', DESK],
  ['desk-projects', 'page=projects', DESK],
];

(async () => {
  const browser = await chromium.launch();
  const results = [];
  for (const [name, query, viewport] of cases) {
    const page = await browser.newPage({ viewport });
    const errors = [];
    page.on('console', m => { if (m.type() === 'error') errors.push(m.text()); });
    page.on('pageerror', e => errors.push(String(e)));
    await page.goto(`${BASE}?${query}`, { waitUntil: 'load' });
    await page.waitForSelector('.app-shell', { timeout: 5000 });
    await page.waitForTimeout(120);
    const diag = await page.evaluate(diagnose);
    await page.screenshot({ path: `${OUT}/${name}.png`, fullPage: false });
    results.push({ name, viewport: `${viewport.width}x${viewport.height}`, errors, ...diag });
    await page.close();
  }
  await browser.close();
  fs.writeFileSync('/tmp/proto-report.json', JSON.stringify(results, null, 2));

  // 汇总问题
  const problems = [];
  for (const r of results) {
    if (r.errors.length) problems.push(`${r.name}: JS 错误 ${JSON.stringify(r.errors.slice(0, 2))}`);
    if (r.name.includes('compare') || r.name.includes('canvas') || r.name.includes('routes') || r.name.includes('panel') || r.name.includes('popover') || r.name.includes('menu') || r.name.includes('muted')) {
      if (r.legacyNavigation) problems.push(`${r.name}: 播放器渲染了旧导航/状态卡 ${r.legacyNavigation}`);
    }
    if (r.name.startsWith('land-') && !r.name.includes('inspect')) {
      if (r.playerTopBar !== 'none') problems.push(`${r.name}: 横屏 TopAppBar 未隐藏 (${r.playerTopBar})`);
      if (r.toolbarPosition !== 'column') problems.push(`${r.name}: 横屏工具栏未置右纵向 (${r.toolbarPosition})`);
    }
    if (r.topTools && r.name.startsWith('compare') && !r.name.startsWith('land-') && !r.name.startsWith('desk-')) {
      if (!r.topTools.shown) problems.push(`${r.name}: 顶部全局工具条未显示`);
      if (!r.topTools.toolbarShown) problems.push(`${r.name}: 顶部全局工具栏未显示`);
    }
    if (r.docOverflow > 0) problems.push(`${r.name} (${r.viewport}): 横向溢出 ${r.docOverflow}px`);
    if (r.overflowing.length) problems.push(`${r.name} (${r.viewport}): 越界/裁切 ${JSON.stringify(r.overflowing.slice(0, 3))}`);
    if (r.overlaps.length) problems.push(`${r.name} (${r.viewport}): 覆盖层叠字 ${JSON.stringify(r.overlaps.slice(0, 3))}`);
    if (r.small.length) problems.push(`${r.name} (${r.viewport}): 触控<48 ${JSON.stringify(r.small.slice(0, 4))}`);
    if (r.tiny.length) problems.push(`${r.name} (${r.viewport}): 字号<11 ${JSON.stringify(r.tiny)}`);
  }
  console.log(`用例 ${results.length} 个，截图 -> ${OUT}`);
  console.log(problems.length ? `\n发现 ${problems.length} 项问题:\n` + problems.join('\n') : '\n全部通过');
})();
