const API = '';  // نفس origin
let quranPageNum = 1;
let tasbeehIdx = 0;

async function api(path, body) {
  const opt = body ? {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(body)} : {};
  const r = await fetch(API + path, opt);
  if (!r.ok) throw new Error('HTTP ' + r.status);
  return r.json();
}

function setStatus(t){ document.getElementById('status').textContent = t; }

// التبويبات
document.querySelectorAll('#tabs button').forEach(b => {
  b.onclick = () => {
    document.querySelectorAll('#tabs button').forEach(x => x.classList.remove('active'));
    document.querySelectorAll('.tab').forEach(x => x.classList.remove('active'));
    b.classList.add('active');
    document.getElementById('tab-' + b.dataset.tab).classList.add('active');
    if (b.dataset.tab === 'islamic') refreshIslamic();
    if (b.dataset.tab === 'quota') refreshQuota();
    if (b.dataset.tab === 'study') refreshStudy();
    if (b.dataset.tab === 'alarms') refreshAlarms();
    if (b.dataset.tab === 'settings') refreshSettings();
  };
});

// ===== المذاكرة =====
async function refreshStudy() {
  try {
    const s = await api('/api/status');
    document.getElementById('study-phase').textContent = s.study?.phase || 'خامل';
    document.getElementById('study-cycles').textContent = s.cycles || 0;
    document.getElementById('study-streak').textContent = s.streak || 0;
  } catch(e){}
  try {
    const t = await api('/api/tasks');
    const ul = document.getElementById('tasks-list');
    ul.innerHTML = '';
    (t.items || []).forEach((x,i) => {
      const li = document.createElement('li');
      li.innerHTML = `<span>${x.done?'✅':'⬜'} ${x.text}</span><button onclick="toggleTask(${i})">تبديل</button>`;
      ul.appendChild(li);
    });
  } catch(e){}
  try {
    const sc = await api('/api/schedule');
    const ul = document.getElementById('schedule-list');
    ul.innerHTML = '';
    (sc.days || []).forEach(d => {
      const li = document.createElement('li');
      li.innerHTML = `<span>${d.name}</span><span>${d.sub1 || '—'} / ${d.sub2 || '—'}</span>`;
      ul.appendChild(li);
    });
  } catch(e){}
}
async function addTask(){
  const inp = document.getElementById('task-input');
  if (!inp.value.trim()) return;
  await api('/api/tasks', {action:'add', text:inp.value.trim()});
  inp.value = '';
  refreshStudy();
}
async function toggleTask(i){ await api('/api/tasks', {action:'toggle', index:i}); refreshStudy(); }

// ===== الحصة =====
async function refreshQuota(){
  try {
    const q = await api('/api/quota');
    document.getElementById('q-phone').textContent = (q.phone_used_gb||0).toFixed(2) + ' GB';
    document.getElementById('q-pc').textContent = (q.pc_used_gb||0).toFixed(2) + ' GB';
    document.getElementById('q-total').textContent = (q.total_gb||0).toFixed(2) + ' GB';
    document.getElementById('q-limit').textContent = (q.limit_gb||0).toFixed(2) + ' GB';
    document.getElementById('q-state').textContent = q.blocked ? '🔴 مقطوع' : '🟢 شغال';
    document.getElementById('q-share').value = q.limit_gb || 10;
  } catch(e){}
}
async function saveQuota(){
  const v = parseFloat(document.getElementById('q-share').value) || 10;
  await api('/api/quota', {limit_gb:v});
  refreshQuota();
}

// ===== الديني =====
const prayers = ['Fajr','Sunrise','Dhuhr','Asr','Maghrib','Isha'];
const prayerAr = {Fajr:'الفجر',Sunrise:'الشروق',Dhuhr:'الظهر',Asr:'العصر',Maghrib:'المغرب',Isha:'العشاء'};
async function refreshIslamic(){
  try {
    const p = await api('/api/prayer');
    const box = document.getElementById('prayer-times');
    box.innerHTML = '';
    prayers.forEach(k => {
      if (p.timings && p.timings[k]) {
        const d = document.createElement('div');
        d.className = 'row';
        d.innerHTML = `<span>${prayerAr[k]}</span><b>${p.timings[k]}</b>`;
        box.appendChild(d);
      }
    });
  } catch(e){}
  loadHadith();
  loadQuran();
}
async function loadHadith(){
  try {
    const h = await api('/api/hadith');
    document.getElementById('hadith-text').textContent = h.text || '—';
  } catch(e){}
}
async function loadQuran(){
  document.getElementById('quran-page-label').textContent = 'صفحة ' + quranPageNum;
  const img = document.getElementById('quran-img');
  img.src = '/api/quran/page/' + quranPageNum;
  img.onerror = () => { img.alt = 'تعذر تحميل الصفحة'; };
}
function quranPage(d){
  quranPageNum = Math.max(1, Math.min(604, quranPageNum + d));
  loadQuran();
}
async function tasbeehTap(){
  try {
    const r = await api('/api/tasbeeh', {action:'tap'});
    document.getElementById('tasbeeh-text').textContent = r.text;
    document.getElementById('tasbeeh-count').textContent = r.count + ' / ' + r.target;
  } catch(e){}
}
async function tasbeehReset(){
  await api('/api/tasbeeh', {action:'reset'});
  tasbeehTap();
}

// ===== المنبهات =====
async function refreshAlarms(){
  try {
    const a = await api('/api/alarms');
    const ul = document.getElementById('alarms-list');
    ul.innerHTML = '';
    (a.items || []).forEach((x,i) => {
      const li = document.createElement('li');
      li.innerHTML = `<span>${x.enabled?'🔔':'🔕'} ${x.hour}:${String(x.minute).padStart(2,'0')} — ${x.label}</span><button onclick="delAlarm(${i})">حذف</button>`;
      ul.appendChild(li);
    });
  } catch(e){}
}
async function addAlarm(){
  const label = document.getElementById('alarm-label').value.trim() || 'منبه';
  const t = document.getElementById('alarm-time').value;
  if (!t) return;
  const [h,m] = t.split(':').map(Number);
  await api('/api/alarms', {action:'add', label, hour:h, minute:m});
  document.getElementById('alarm-label').value = '';
  refreshAlarms();
}
async function delAlarm(i){ await api('/api/alarms', {action:'del', index:i}); refreshAlarms(); }

// ===== الإعدادات =====
async function refreshSettings(){
  try {
    const s = await api('/api/server');
    document.getElementById('srv-ip').textContent = s.ip || '—';
    document.getElementById('srv-state').textContent = s.running ? '🟢 شغال' : '🔴 متوقف';
    document.getElementById('mode-source').textContent = s.pcConnected ? 'الكمبيوتر' : 'مستقل';
    document.getElementById('opt-only-wifi').checked = !!s.onlyWifi;
  } catch(e){}
}
async function toggleServer(){ await api('/api/server', {action:'toggle'}); refreshSettings(); }
async function saveOpt(k,v){ await api('/api/settings', {key:k, value:v}); }
function openPerm(kind){
  if (window.Android && window.Android.openPerm) window.Android.openPerm(kind);
}

// ===== تشغيل =====
setStatus('جاهز');
refreshStudy();
setInterval(refreshStudy, 5000);
setInterval(() => { if (document.getElementById('tab-quota').classList.contains('active')) refreshQuota(); }, 3000);
