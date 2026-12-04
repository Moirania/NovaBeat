/* NovaBeat Linux 前端：只与 127.0.0.1 的本地服务通信，不直连任何音源 CDN。 */
const $ = id => document.getElementById(id);
const A = $('audio'), V = $('video');
const S = {
  tracks: [], current: -1, urls: [], urlIdx: 0,
  loop: 'list', playing: false, lines: [],
  sources: new Set(['local', 'netease', 'bili', 'custom', 'server']),
  recommendRound: 0,
  videoMode: false, lastResolve: null, dlId: null,
};

async function api(path, opt) {
  const r = await fetch(path, opt);
  if (!r.ok && !path.startsWith('/api/stream')) throw new Error('HTTP ' + r.status);
  return r.json();
}
function esc(s) { return String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }
function fmt(ms) {
  if (!isFinite(ms) || ms < 0) ms = 0;
  const s = Math.floor(ms / 1000);
  return String(Math.floor(s / 60)).padStart(2, '0') + ':' + String(s % 60).padStart(2, '0');
}
function toast(msg) { $('status').textContent = msg; }

/* ── 初始化 ─────────────────────────────────────────── */
async function boot() {
  try {
    const h = await api('/api/health');
    $('ver').textContent = h.version + ' · Java ' + h.java;
    $('health').textContent = '● 服务已连接 · 127.0.0.1';
    $('about').innerHTML = 'NovaBeat Linux ' + esc(h.version) + '<br>'
      + '使用 NeriPlayer 移植的登录/取流源码（GPL-3.0-or-later），致谢见 NOTICE.md。<br>'
      + '音源由用户自行导入；本软件不内置媒体内容、密钥或规避付费/DRM/地区限制的方案。<br>'
      + '日志：' + esc(h.log);
    if (!h.consent) $('consentMask').classList.remove('hidden');
  } catch (e) { $('health').textContent = '● 服务未连接：' + e.message; }
  try {
    const s = await api('/api/sources');
    const box = $('sourceChips');
    box.innerHTML = '';
    s.forEach(x => {
      const b = document.createElement('button');
      b.className = 'chip' + (S.sources.has(x.id) && x.id !== 'ncm' ? ' on' : '');
      b.textContent = x.label;
      b.onclick = () => {
        if (S.sources.has(x.id)) S.sources.delete(x.id); else S.sources.add(x.id);
        b.classList.toggle('on', S.sources.has(x.id));
      };
      box.appendChild(b);
    });
  } catch (e) {}
  try {
    const c = await api('/api/config');
    fillConfig(c);
  } catch (e) {}
  loadLocal();
  refreshCustom();
}

function fillConfig(c) {
  $('port').value = c.port || 18732;
  $('pluginsUrl').value = c.pluginsUrl || '';
  $('serverUrl').value = c.serverUrl || '';
  $('serverUser').value = c.serverUser || '';
  $('localFolders').value = c.localFolders || '';
  $('mpris').checked = c.mpris !== false;
  $('ncmPath').value = c.ncmPath || '';
  $('ncmEnabled').checked = c.ncmEnabled !== false;
  $('neteaseCookie').placeholder = c.neteaseCookie || '粘贴 Cookie，留空即匿名';
  $('biliCookie').placeholder = c.biliCookie || '可扫码登录，也可手动粘贴';
  $('ytCookie').placeholder = c.ytCookie || '';
}

async function loadLocal() {
  const d = await api('/api/local');
  S.tracks = d.tracks;
  $('listTitle').textContent = '本地音乐 · ' + d.tracks.length + ' 首';
  render();
  toast('离线可播；在线曲目请搜索或导入音源');
}

function render() {
  const box = $('tracks');
  if (!S.tracks.length) { box.innerHTML = '<div class="lyric-empty">没有曲目，换个关键词或音源试试</div>'; return; }
  box.innerHTML = S.tracks.map((t, i) => `
    <div class="track ${i === S.current ? 'active' : ''}" data-i="${i}">
      <div class="cover">${t.cover ? `<img src="${esc(t.cover)}" onerror="this.parentNode.textContent='♪'">` : '♪'}</div>
      <div class="info"><div class="t">${esc(t.title)}</div><div class="a">${esc(t.artist)}</div></div>
      <span class="src">${esc(srcLabel(t.source))}</span>
    </div>`).join('');
  box.querySelectorAll('.track').forEach(el => el.onclick = () => playAt(+el.dataset.i));
}
function srcLabel(s) {
  return ({local:'本地', netease:'网易云', bili:'B站', custom:'自定义', server:'自建', plugin:'插件'})[s] || s;
}

/* ── 搜索 ───────────────────────────────────────────── */
async function doSearch() {
  const q = $('q').value.trim();
  if (!q) { loadLocal(); return; }
  if (/^BV[0-9A-Za-z]{10}$/.test(q) || /fid=|media_id=|^\d{6,}$/.test(q)) {
    toast('识别为 BV / 收藏夹，展开中…');
    const d = await api('/api/bv?input=' + encodeURIComponent(q));
    S.tracks = d.tracks || [];
    $('listTitle').textContent = 'BV / 收藏夹 · ' + S.tracks.length + ' 条';
    render(); toast('已展开 ' + (d.count || 0) + ' 条分 P / 曲目');
    return;
  }
  toast('正在检索音源…');
  try {
    const d = await api('/api/search?q=' + encodeURIComponent(q) + '&sources=' + [...S.sources].join(','));
    S.tracks = d.tracks;
    $('listTitle').textContent = '「' + q + '」· ' + d.tracks.length + ' 条';
    render();
    const by = Object.entries(d.bySource).map(([k, v]) => srcLabel(k) + ' ' + v).join(' · ');
    toast(by + ' · ' + d.elapsedMs + 'ms');
  } catch (e) { toast('检索失败：' + e.message); }
}

/* ── 播放 ───────────────────────────────────────────── */
async function playAt(i) {
  if (i < 0 || i >= S.tracks.length) return;
  S.current = i;
  const t = S.tracks[i];
  render();
  $('nowTitle').textContent = t.title;
  $('nowArtist').textContent = t.artist;
  $('nowArt').innerHTML = t.cover ? `<img src="${esc(t.cover)}" onerror="this.parentNode.innerHTML='<span>♪</span>'">` : '<span>♪</span>';
  toast('正在取流 ' + t.title + ' …');

  let d;
  try {
    d = await api('/api/resolve?source=' + encodeURIComponent(t.source)
      + '&id=' + encodeURIComponent(t.rawId || t.url || t.id)
      + '&title=' + encodeURIComponent(t.title || '') + '&artist=' + encodeURIComponent(t.artist || '')
      + '&mode=' + (S.videoMode ? 'video' : 'audio') + '&probe=1');
  } catch (e) { toast('取流失败：' + e.message); return; }
  S.lastResolve = d; S.urls = d.urls || []; S.urlIdx = 0;

  if (!S.urls.length) {
    toast('没有可用直链：可能需登录、VIP/下架，或 CDN 403。可换音源或稍后重试');
    return;
  }
  startCandidate();

  if (t.source === 'netease') loadLyric(t);
  else if (t.source === 'ncm') loadNcmLyric(t);
  else clearLyric();
  if (t.source === 'bili' && (d.hasVideo || (d.combinedUrls || []).length)) showVideoButton(t);
  else hideVideoButton();
  pushState();
}

function startCandidate() {
  if (S.urlIdx >= S.urls.length) { toast('全部候选不可用，已停止'); S.playing = false; return; }
  const u = S.urls[S.urlIdx];
  const el = S.videoMode ? V : A;
  el.src = u;
  el.load();
  el.play().then(() => {
    S.playing = true; $('playBtn').textContent = '⏸';
    toast('出声了 · 候选 ' + (S.urlIdx + 1) + '/' + S.urls.length);
  }).catch(e => { nextCandidate('播放被拒 ' + e.message); });
  pushState();
}
function nextCandidate(why) {
  if (S.urlIdx + 1 < S.urls.length) {
    S.urlIdx++;
    toast((why || '当前线路不可用') + '，自动切下一条候选 ' + (S.urlIdx + 1) + '/' + S.urls.length);
    startCandidate();
  } else { toast('全部候选不可用：' + (why || '') + '。可重试或换音源'); S.playing = false; $('playBtn').textContent = '▶'; }
}
A.addEventListener('error', () => { if (A.src) nextCandidate('音源地址不可用'); });
V.addEventListener('error', () => { if (V.src) nextCandidate('视频地址不可用'); });
A.addEventListener('timeupdate', () => {
  if (!A.duration) return;
  $('seek').value = Math.floor(A.currentTime / A.duration * 1000);
  $('tCur').textContent = fmt(A.currentTime * 1000);
  $('tDur').textContent = fmt(A.duration * 1000);
  highlightLyric(A.currentTime * 1000);
  pushState(true);
});
V.addEventListener('timeupdate', () => highlightLyric(V.currentTime * 1000));
A.addEventListener('ended', onEnded);
V.addEventListener('ended', onEnded);
A.addEventListener('play', () => { S.playing = true; $('playBtn').textContent = '⏸'; pushState(); });
A.addEventListener('pause', () => { S.playing = false; $('playBtn').textContent = '▶'; pushState(); });

function onEnded() {
  if (S.loop === 'one') { const el = S.videoMode ? V : A; el.currentTime = 0; el.play(); return; }
  if (S.loop === 'list' && S.tracks.length) { playAt((S.current + 1) % S.tracks.length); return; }
  S.playing = false; $('playBtn').textContent = '▶';
}

/* ── 歌词 ───────────────────────────────────────────── */
async function loadLyric(t) {
  const d = await api('/api/lyric?source=netease&id=' + encodeURIComponent(t.rawId));
  setLyric(d.lines || []);
}
async function loadNcmLyric(t) {
  const sid = t.ncmEncryptedId || t.ncmOriginalId || t.rawId || '';
  if (!sid) { clearLyric(); return; }
  try {
    const d = await api('/api/ncm/lyric?songId=' + encodeURIComponent(sid));
    setLyric(d.lines || []);
  } catch (e) { clearLyric(); }
}
function setLyric(lines) {
  S.lines = lines;
  const b = $('lyricBox');
  if (!lines.length) { b.innerHTML = '<div class="lyric-empty">暂无歌词 · 点此导入 LRC 文件</div>'; bindLyricImport(); return; }
  b.innerHTML = lines.map((l, i) => `<div class="lyric-line" data-i="${i}">${esc(l.text)}</div>`).join('');
}
function clearLyric() { S.lines = []; $('lyricBox').innerHTML = '<div class="lyric-empty">该音源暂无在线歌词 · 点此导入 LRC 文件</div>'; bindLyricImport(); }
function bindLyricImport() {
  const el = $('lyricBox').querySelector('.lyric-empty');
  if (!el) return;
  el.style.cursor = 'pointer';
  el.onclick = () => {
    const f = document.createElement('input'); f.type = 'file'; f.accept = '.lrc,.txt,*/*';
    f.onchange = async () => {
      const raw = await f.files[0].text();
      const d = await api('/api/lyric/import', {method:'POST', body: JSON.stringify({raw})});
      setLyric(d.lines || []);
      toast('LRC 已导入并清洗，' + (d.lines || []).length + ' 行');
    };
    f.click();
  };
}
function highlightLyric(ms) {
  let idx = -1;
  for (let i = 0; i < S.lines.length; i++) if (S.lines[i].t <= ms) idx = i; else break;
  const box = $('lyricBox');
  box.querySelectorAll('.lyric-line').forEach((el, i) => el.classList.toggle('on', i === idx));
  if (idx >= 0) {
    const el = box.querySelector('.lyric-line.on');
    if (el) box.scrollTop = el.offsetTop - box.offsetTop - box.clientHeight / 2;
  }
}

/* ── 视频 ───────────────────────────────────────────── */
function showVideoButton(t) {
  let b = $('videoEntryBtn');
  if (!b) {
    b = document.createElement('button'); b.id = 'videoEntryBtn'; b.className = 'chip-btn';
    b.textContent = '▶ 看画面';
    b.onclick = () => openVideo();
    $('dlBtn').after(b);
  }
  b.classList.remove('hidden');
}
function hideVideoButton() { const b = $('videoEntryBtn'); if (b) b.classList.add('hidden'); }
async function openVideo() {
  const t = S.tracks[S.current]; if (!t) return;
  $('videoState').textContent = '正在取带画面的流…';
  const d = await api('/api/resolve?source=bili&id=' + encodeURIComponent(t.rawId) + '&mode=video&probe=1');
  S.lastResolve = d;
  const combined = d.combinedUrls || [];
  if (combined.length) {
    S.videoMode = true; S.urls = combined; S.urlIdx = 0;
    $('videoWrap').classList.remove('hidden');
    $('nowArt').classList.add('hidden');
    V.className = 'contain';
    A.pause();
    startCandidate();
    $('videoState').textContent = '合并流 · 音视频同轨 · AVC/合并候选 ' + combined.length + ' 条';
  } else if ((d.videoUrls || []).length && (d.audioUrls || []).length) {
    $('videoWrap').classList.remove('hidden');
    $('videoState').textContent = '该稿件只有 dash 分离流，浏览器无法把两条轨合成一个画面；请用「↓ 下载 → 视频」由 ffmpeg 本地封装后用系统播放器打开。';
  } else {
    $('videoState').textContent = '拿不到视频轨或合并流（CDN 403 / 需登录）。可重试或降档。';
    $('videoWrap').classList.remove('hidden');
  }
}
function closeVideo() {
  V.pause(); V.removeAttribute('src'); V.load();
  $('videoWrap').classList.add('hidden');
  $('nowArt').classList.remove('hidden');
  S.videoMode = false;
  if (S.current >= 0) playAt(S.current);
}

/* ── 下载 ───────────────────────────────────────────── */
function openDownload() {
  const t = S.tracks[S.current]; if (!t) { toast('先点一首歌'); return; }
  const d = S.lastResolve || {};
  if (t.source === 'bili') {
    modal('选择下载内容', `<p>「${esc(t.title)}」来自 B站，可下载纯音频或带画面视频。</p>
      <div class="row"><button class="btn-primary" id="dlAudio">下载音频</button>
      <button class="btn-primary" id="dlVideo">下载视频</button></div>
      <p class="hint">视频落 ~/Videos/NovaBeat；dash 分离流由 ffmpeg -c copy 本地封装，未安装 ffmpeg 时降级为「画面 + 音频」两个文件。</p>`);
    $('dlAudio').onclick = () => { closeModal(); startDownload('audio'); };
    $('dlVideo').onclick = () => { closeModal(); startDownload('video'); };
  } else startDownload('audio');
}
async function startDownload(mode) {
  const t = S.tracks[S.current];
  const d = S.lastResolve || {};
  const raw = await api('/api/resolve?source=' + encodeURIComponent(t.source)
    + '&id=' + encodeURIComponent(t.rawId || t.url || t.id) + '&mode=' + mode);
  const body = {
    title: t.title, mode,
    urls: raw.urls || [],
    videoUrls: d.videoUrls || [], audioUrls: d.audioUrls || [],
  };
  if (mode === 'video' && !(d.videoUrls || []).length && !(raw.combinedUrls || []).length) {
    toast('没有视频轨可下载'); return;
  }
  const r = await api('/api/download', {method:'POST', body: JSON.stringify(body)});
  S.dlId = r.id;
  $('importProgress').classList.remove('hidden');
  toast('开始下载 ' + t.title + ' …');
  pollDownload();
}
async function pollDownload() {
  if (!S.dlId) return;
  const s = await api('/api/download/status?id=' + S.dlId);
  $('importBar').style.width = (s.percent || 0) + '%';
  $('importText').textContent = (s.detail || s.state || '') + ' · ' + (s.percent || 0) + '%';
  if (s.state === 'running') setTimeout(pollDownload, 600);
  else if (s.state === 'done') toast('下载完成：' + s.detail);
  else toast('下载失败：' + s.detail);
}

/* ── 状态 / MPRIS ───────────────────────────────────── */
let stateAt = 0;
function pushState(quiet) {
  const t = S.tracks[S.current] || {};
  const el = S.videoMode ? V : A;
  STATE_PENDING = {
    title: t.title || '', artist: t.artist || '', playing: S.playing,
    positionMs: Math.floor((el.currentTime || 0) * 1000),
    durationMs: Math.floor((el.duration || 0) * 1000),
  };
  if (!quiet && Date.now() - stateAt > 200) { stateAt = Date.now(); sendState(); }
}
let STATE_PENDING = {};
setInterval(() => { if (STATE_PENDING.title) sendState(); }, 2000);
function sendState() {
  fetch('/api/state', {method:'POST', body: JSON.stringify(STATE_PENDING)}).catch(() => {});
}

/* ── 设置 ───────────────────────────────────────────── */
async function saveSettings() {
  const body = {
    port: +$('port').value || 18732,
    pluginsUrl: $('pluginsUrl').value.trim(),
    serverUrl: $('serverUrl').value.trim(),
    serverUser: $('serverUser').value.trim(),
    serverPass: $('serverPass').value,
    localFolders: $('localFolders').value,
    mpris: $('mpris').checked,
    ncmPath: $('ncmPath').value.trim(),
    ncmEnabled: $('ncmEnabled').checked,
  };
  if ($('neteaseCookie').value.trim()) body.neteaseCookie = $('neteaseCookie').value.trim();
  if ($('biliCookie').value.trim()) body.biliCookie = $('biliCookie').value.trim();
  if ($('ytCookie').value.trim()) body.ytCookie = $('ytCookie').value.trim();
  await api('/api/config', {method:'POST', body: JSON.stringify(body)});
  toast('设置已保存本机');
}
async function refreshCustom() {
  const d = await api('/api/custom/list');
  $('customList').innerHTML = d.sources.length
    ? d.sources.map(s => `<div class="mini-item"><span class="ok">●</span><span>${esc(s.name)}</span><span class="spacer"></span>
        <button class="text-btn" data-n="${esc(s.name)}">移除</button></div>`).join('')
    : '<div class="hint">暂无自定义音源</div>';
  $('customList').querySelectorAll('button').forEach(b =>
    b.onclick = async () => { await api('/api/custom/remove?name=' + encodeURIComponent(b.dataset.n)); refreshCustom(); });
}
function progress(pct, text) {
  $('importProgress').classList.remove('hidden');
  $('importBar').style.width = pct + '%';
  $('importText').textContent = text + ' · ' + pct + '%';
}
async function doAddCustom(text) {
  progress(20, '读取配置');
  const r = await api('/api/custom/add', {method:'POST', body: JSON.stringify({config: text})});
  progress(100, r.ok ? '导入成功' : '导入失败');
  if (!r.ok) toast(r.error || '配置无法解析'); else toast('已导入 ' + r.name);
  refreshCustom();
  setTimeout(() => $('importProgress').classList.add('hidden'), 1800);
}
async function doPluginImport() {
  if (!await ensureConsent()) return;
  progress(30, '拉取订阅索引');
  const r = await api('/api/plugins/import', {method:'POST', body: JSON.stringify({url: $('pluginsUrl').value})});
  progress(100, r.ok ? '索引可用' : '导入失败');
  $('pluginResult').innerHTML = `<div class="mini-item"><span class="${r.ok?'ok':'no'}">${r.ok?'●':'✕'}</span>
    ${r.ok ? '插件 ' + r.count + ' 个 · ' + r.bytes + ' B' : esc(r.error)}</div>`;
  toast(r.ok ? r.note : r.error);
  setTimeout(() => $('importProgress').classList.add('hidden'), 1800);
}
async function doPluginTest() {
  progress(30, '逐项连接测试');
  const r = await api('/api/plugins/test');
  progress(100, '测试完成');
  $('pluginResult').innerHTML = r.steps.map(s =>
    `<div class="mini-item"><span class="${s.ok?'ok':'no'}">${s.ok?'✓':'✕'}</span>
     <span>${esc(s.name)}</span><span class="spacer"></span><span>${esc(s.detail)}</span></div>`).join('');
  setTimeout(() => $('importProgress').classList.add('hidden'), 1800);
}
function ensureConsent() {
  return api('/api/config').then(c => {
    if (c.consent) return true;
    $('consentMask').classList.remove('hidden');
    return false;
  });
}

/* ── 扫码登录 ───────────────────────────────────────── */
let qrTimer = null;
async function startQr() {
  const r = await api('/api/qr/generate');
  if (!r.ok) { $('qrState').textContent = r.error; return; }
  $('qrBox').classList.remove('hidden');
  $('qrBox').innerHTML = (r.qrText ? `<pre style="font-size:8px;line-height:8px;white-space:pre">${esc(r.qrText)}</pre>` : '<div>本机未检测到 qrencode，请用下方链接生成二维码：</div>')
    + `<div style="margin:8px 0;word-break:break-all">${esc(r.url)}</div>`
    <div class="hint">本机未检测到 qrencode 时只显示链接；也可用手机打开后确认登录。状态：<b id="qrSt">等待扫码</b></div>`;
  $('qrState').textContent = '轮询中…';
  clearInterval(qrTimer);
  qrTimer = setInterval(async () => {
    const p = await api('/api/qr/poll');
    const st = $('qrSt'); if (st) st.textContent = ({success:'登录成功', expired:'二维码已过期', scanned:'已扫码，待确认', waiting:'等待扫码'})[p.status] || p.status;
    if (p.status === 'success' || p.status === 'expired') {
      clearInterval(qrTimer); $('qrState').textContent = p.status === 'success' ? 'Cookie 已写入本机' : '已过期，请重新生成';
    }
  }, 1500);
}

/* ── 弹窗 / 事件绑定 ────────────────────────────────── */
function modal(title, html) {
  $('modalTitle').textContent = title; $('modalBody').innerHTML = html;
  $('modalMask').classList.remove('hidden');
}
function closeModal() { $('modalMask').classList.add('hidden'); }

$('go').onclick = doSearch;
$('q').addEventListener('keydown', e => { if (e.key === 'Enter') doSearch(); });
$('refreshBtn').onclick = loadLocal;
$('bvBtn').onclick = () => { $('q').value = ''; $('q').focus(); toast('直接输入 BV 号或收藏夹链接后回车即可展开全部分 P'); };
$('playBtn').onclick = () => {
  if (S.current < 0) { if (S.tracks.length) playAt(0); return; }
  const el = S.videoMode ? V : A;
  if (el.paused) el.play(); else el.pause();
};
$('prevBtn').onclick = () => playAt((S.current - 1 + S.tracks.length) % S.tracks.length);
$('nextBtn').onclick = () => playAt((S.current + 1) % S.tracks.length);
$('seek').oninput = e => {
  const el = S.videoMode ? V : A;
  if (el.duration) el.currentTime = e.target.value / 1000 * el.duration;
};
$('speed').onchange = e => { A.playbackRate = +e.target.value; V.playbackRate = +e.target.value; };
$('loopBtn').onclick = () => {
  const modes = [['list','列表循环'], ['off','不循环'], ['one','单曲循环']];
  const i = modes.findIndex(m => m[0] === S.loop);
  S.loop = modes[(i + 1) % 3][0];
  $('loopBtn').textContent = modes[(i + 1) % 3][1];
};
$('dlBtn').onclick = openDownload;
$('videoBack').onclick = closeVideo;
$('fitBtn').onclick = () => {
  const fill = V.classList.contains('cover');
  V.className = fill ? 'contain' : 'cover';
  $('fitBtn').textContent = fill ? '自适应（不拉伸）' : '铺满裁剪（刷视频）';
  $('fitBtn').classList.toggle('on', !fill);
};
$('settingsBtn').onclick = () => $('drawer').classList.remove('hidden');
$('closeDrawer').onclick = () => $('drawer').classList.add('hidden');
$('saveBtn').onclick = saveSettings;
$('addCustomBtn').onclick = () => doAddCustom($('customCfg').value);
$('pickCustomBtn').onclick = () => $('customFile').click();
$('customFile').onchange = async e => { if (e.target.files[0]) doAddCustom(await e.target.files[0].text()); };
$('pluginImportBtn').onclick = doPluginImport;
$('pluginTestBtn').onclick = doPluginTest;
$('qrBtn').onclick = startQr;
$('exportLogBtn').onclick = () => location.href = '/api/logs/export';
$('logsBtn').onclick = async () => {
  $('logText').textContent = await (await fetch('/api/logs')).text();
  $('logMask').classList.remove('hidden');
};
$('logRefresh').onclick = async () => { $('logText').textContent = await (await fetch('/api/logs')).text(); };
$('logExport').onclick = () => location.href = '/api/logs/export';
$('logClose').onclick = () => $('logMask').classList.add('hidden');
$('modalClose').onclick = closeModal;
$('consentYes').onclick = async () => {
  await api('/api/config', {method:'POST', body: JSON.stringify({consent:true})});
  $('consentMask').classList.add('hidden');
  $('settingsBtn').click();
  toast('已同意声明，可在设置里导入音源订阅');
};
$('consentNo').onclick = () => { $('consentMask').classList.add('hidden'); toast('未同意，本地与官方音源仍可正常使用'); };

/* ── ncm-cli ─────────────────────────────────────────── */
$('ncmStatusBtn').onclick = async () => {
  $('ncmStatus').innerHTML = '<div class="mini-item">检测中…</div>';
  const r = await api('/api/ncm/status');
  const rows = [];
  rows.push(`<div class="mini-item"><span class="${r.installed?'ok':'no'}">${r.installed?'●':'✕'}</span>
    <span>安装</span><span class="spacer"></span><span>${esc(r.version || '未检测到')}</span></div>`);
  rows.push(`<div class="mini-item"><span class="${r.state==='ready'?'ok':'no'}">${r.state==='ready'?'●':'✕'}</span>
    <span>凭证 / 登录</span><span class="spacer"></span><span>${esc(r.state)}</span></div>`);
  if ((r.helpCommands || []).length)
    rows.push(`<div class="mini-item"><span class="ok">●</span><span>--help 发现</span>
      <span class="spacer"></span><span>${esc(r.helpCommands.slice(0, 12).join(' / '))}</span></div>`);
  (r.commands || []).forEach(c => rows.push(`<div class="mini-item"><code>${esc(c)}</code></div>`));
  $('ncmStatus').innerHTML = rows.join('');
  toast(r.message);
};
$('recommendBtn').onclick = async () => {
  toast('正在按最近播放生成推荐关键词…');
  try {
    const d = await api('/api/ncm/recommend?rounds=' + (++S.recommendRound));
    S.tracks = d.tracks || [];
    $('listTitle').textContent = '为你推荐 · CLI · ' + S.tracks.length + ' 条';
    render();
    toast((d.reason || '') + ' · ' + (d.method || ''));
  } catch (e) { toast('推荐失败：' + e.message); }
};

boot();
