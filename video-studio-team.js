/* MohAI Video Studio Team — additive module
   Install: add <script src="modules/video-studio-team.js"></script> before </body>.
   Uses the existing MohAI project store and chat UI; no paid service is called.
*/
(() => {
  'use strict';
  const $ = (id) => document.getElementById(id);
  const KEY = 'studioProjects';
  const STAGES = [
    { id:'producer', title:'مدير الإنتاج', icon:'🧭', task:'حوّل الفكرة إلى موجز إنتاج احترافي: الجمهور، الهدف، الرسالة، المنصة، المدة المقترحة، النبرة، المخرجات، المخاطر، وخطة التنفيذ. لا تخترع حقائق غير مذكورة؛ ضع الأسئلة المفتوحة بوضوح.' },
    { id:'writer', title:'كاتب السيناريو', icon:'✍️', task:'اكتب معالجة إبداعية ثم سيناريو قابل للتنفيذ. قسّم العمل إلى مشاهد مرقمة، ولكل مشهد المكان والزمان والفعل والحوار والتعليق الصوتي والمدة. حافظ على الفكرة الأساسية.' },
    { id:'director', title:'المخرج الإبداعي', icon:'🎬', task:'حوّل السيناريو إلى رؤية إخراجية: أسلوب بصري، لوحة ألوان، إضاءة، عدسات/زوايا بصورة وصفية، حركة الكاميرا، الإيقاع، الانتقالات، وتوجيه الأداء. اربط كل قرار بمشهد محدد.' },
    { id:'designer', title:'مصمم المشاهد والشخصيات', icon:'🎨', task:'أنشئ دليل تصميم مرئي للشخصيات والمواقع والملابس والإكسسوارات والخلفيات. حدّد السمات الثابتة التي يجب ألا تتغير بين اللقطات، واكتب وصفاً مستقلاً لكل أصل بصري مطلوب.' },
    { id:'sound', title:'مهندس الصوت', icon:'🎧', task:'ضع خطة صوتية مشهدية تشمل الحوار والتعليق والمؤثرات والأجواء والموسيقى المقترحة ومستوياتها وانتقالاتها. لا تنسب موسيقى محمية إلى أنها متاحة مجاناً.' },
    { id:'assets', title:'مخطط التوليد', icon:'🪄', task:'جهّز قائمة الأصول المطلوبة لكل مشهد، واكتب prompts عملية لتوليد الصور/الفيديو مع مواصفات النسبة والمدة والحركة والاستمرارية. ميّز بوضوح بين ما يمكن تحضيره نصياً وما يتطلب محرك توليد خارجي.' },
    { id:'editor', title:'المونتير', icon:'✂️', task:'أنشئ خطة مونتاج زمنية بالثواني: ترتيب اللقطات، المدة، القطع والانتقالات، النصوص على الشاشة، مزامنة الصوت، وإيقاع المشاهد. لا تدّع أنك عدّلت ملفات الوسائط فعلياً.' },
    { id:'review', title:'المدقق الفني', icon:'🔍', task:'راجع جميع المخرجات السابقة مراجعة صارمة: تناقضات السيناريو، أخطاء اللغة، الاستمرارية، وضوح الرسالة، الإيقاع، الصوت، النواقص، ومخاطر حقوق الاستخدام. أعطِ قائمة إصلاحات مرتبة حسب الأولوية ومعايير قبول قابلة للفحص.' },
    { id:'final', title:'المنتج النهائي', icon:'🏁', task:'اجمع المخرجات في وثيقة تسليم نهائية منظمة: موجز، سيناريو، قائمة مشاهد، دليل الشخصيات والمواقع، خطة الصوت، قائمة الأصول، خطة المونتاج، تقرير التدقيق، والنواقص المتبقية. لا تعلن أن الفيديو النهائي جاهز إذا لم يتم توليده وتركيبه فعلياً.' }
  ];

  const readProjects = () => {
    try { const v = JSON.parse(localStorage.getItem(KEY) || '[]'); return Array.isArray(v) ? v : []; }
    catch (_) { return []; }
  };
  const writeProjects = (items) => {
    try { localStorage.setItem(KEY, JSON.stringify(items)); return true; }
    catch (_) { return false; }
  };
  const getSelected = () => $('mohaiTeamProject')?.value || '';
  const updateProject = (id, fn) => {
    const all = readProjects();
    const p = all.find(x => x.id === id);
    if (!p) return null;
    fn(p);
    p.updated = new Date().toISOString();
    writeProjects(all);
    return p;
  };
  const status = (s) => { const el=$('mohaiTeamStatus'); if(el) el.textContent=s; };
  const safe = (v) => String(v ?? '');
  const create = (tag, attrs={}, text='') => {
    const el=document.createElement(tag);
    Object.entries(attrs).forEach(([k,v]) => {
      if(k==='class') el.className=v;
      else if(k==='style') el.setAttribute('style',v);
      else el.setAttribute(k,v);
    });
    if(text) el.textContent=text;
    return el;
  };
  const refreshSelect = () => {
    const sel=$('mohaiTeamProject'); if(!sel) return;
    const prior=sel.value, items=readProjects();
    sel.replaceChildren(create('option',{value:''},'اختر مشروعاً محفوظاً'));
    items.forEach(p=>sel.append(create('option',{value:p.id},p.name || 'مشروع بدون اسم')));
    if(items.some(p=>p.id===prior)) sel.value=prior;
    else if(items.length) sel.value=items[0].id;
    renderStageLog();
  };
  const currentProject = () => readProjects().find(p=>p.id===getSelected());
  const renderStageLog = () => {
    const host=$('mohaiTeamLog'); if(!host) return;
    const p=currentProject();
    host.replaceChildren();
    if(!p){host.textContent='اختر مشروعاً لعرض سجل فريق الإنتاج.';return;}
    const records=p.memory?.productionStages || {};
    STAGES.forEach(s=>{
      const r=records[s.id];
      const card=create('div',{class:'mohai-stage-record'});
      const head=create('b',{},`${s.icon} ${s.title}`);
      const state=create('span',{class:'mohai-stage-state'},r?.status==='done'?'مكتملة':r?.status==='running'?'قيد التنفيذ':'لم تبدأ');
      card.append(head,state);
      if(r?.output) card.append(create('p',{},r.output.slice(0,700)+(r.output.length>700?'…':'')));
      host.append(card);
    });
  };
  const sendPrompt = (prompt) => {
    const q=$('q'), send=$('send');
    if(!q || !send){status('تعذر العثور على واجهة المحادثة الحالية.');return false;}
    q.value=prompt;
    q.dispatchEvent(new Event('input',{bubbles:true}));
    send.click();
    return true;
  };
  let observer=null, captureTimer=null;
  const watchLatestAssistant = (projectId, stageId) => {
    const log=$('log');
    if(!log) return;
    if(observer) observer.disconnect();
    let captured=new Set();
    observer=new MutationObserver(()=>{
      const nodes=[...log.querySelectorAll('.m:not(.me)')];
      const latest=nodes[nodes.length-1];
      if(!latest || captured.has(latest)) return;
      const content=(latest.innerText || latest.textContent || '').trim();
      if(content.length<20) return;
      captured.add(latest);
      clearTimeout(captureTimer);
      captureTimer=setTimeout(()=>{
        updateProject(projectId,p=>{
          p.memory=p.memory||{};
          p.memory.productionStages=p.memory.productionStages||{};
          const old=p.memory.productionStages[stageId]||{};
          p.memory.productionStages[stageId]={...old,status:'done',output:content,completedAt:new Date().toISOString()};
          p.memory.reviewNotes=p.memory.reviewNotes||[];
          if(stageId==='review') p.memory.reviewNotes.push({date:new Date().toISOString(),note:content});
          p.memory.versions=p.memory.versions||[];
          p.memory.versions.push({date:new Date().toISOString(),stage:stageId,summary:content.slice(0,500)});
          p.memory.versions=p.memory.versions.slice(-50);
        });
        status('تم حفظ مخرجات المرحلة في ذاكرة المشروع.');
        renderStageLog();
      },900);
    });
    observer.observe(log,{childList:true,subtree:true,characterData:true});
  };
  const runStage = (stage) => {
    const p=currentProject();
    if(!p){status('أنشئ مشروع فيديو أو اختر مشروعاً محفوظاً أولاً.');return;}
    const previous=p.memory?.productionStages || {};
    const idx=STAGES.findIndex(s=>s.id===stage.id);
    const missing=STAGES.slice(0,idx).filter(s=>!previous[s.id]?.output);
    if(missing.length){
      status('ابدأ بالمراحل السابقة أولاً: '+missing.map(x=>x.title).join('، '));
      return;
    }
    updateProject(p.id,x=>{
      x.memory=x.memory||{};
      x.memory.productionStages=x.memory.productionStages||{};
      x.memory.productionStages[stage.id]={status:'running',startedAt:new Date().toISOString()};
    });
    const fresh=currentProject();
    const prompt=[
      `أنت الآن وكيل متخصص ضمن فريق إنتاج فيديو احترافي في MohAI.`,
      `اسم المشروع: ${fresh.name || ''}`,
      `نوع المشروع: ${fresh.type || 'فيديو'}`,
      `الفكرة الأصلية:\n${fresh.brief || ''}`,
      `ذاكرة المشروع وقواعد الاستمرارية:\n${JSON.stringify(fresh.memory || {},null,2)}`,
      `مخرجات المراحل السابقة:\n${JSON.stringify(fresh.memory?.productionStages || {},null,2)}`,
      `مهمتك — ${stage.title}:\n${stage.task}`,
      `أخرج نتيجة منظمة وعملية باللغة العربية. لا تدّع تنفيذ عمليات خارج قدرات المحادثة. افصل الحقائق عن الافتراضات، وسجّل الأسئلة والنواقص بدلاً من اختراع التفاصيل.`
    ].join('\n\n');
    watchLatestAssistant(fresh.id,stage.id);
    if(sendPrompt(prompt)) status(`أُرسلت مهمة ${stage.title}. ستُحفظ إجابة المساعد في سجل المشروع عند اكتمالها.`);
  };
  const buildUI = () => {
    const studio=$('studio');
    if(!studio || $('mohaiVideoTeam')) return;
    const card=create('div',{class:'panel-card',id:'mohaiVideoTeam'});
    card.append(create('span',{class:'status-chip'},'فريق إنتاج فيديو مرتبط بذاكرة المشروع'));
    card.append(create('h3',{},'غرفة عمليات الإنتاج الذكي'));
    card.append(create('p',{},'نفّذ كل مرحلة بالتتابع. يقرأ كل وكيل فكرة المشروع وذاكرته ونتائج المراحل السابقة. تُحفظ الإجابات المكتملة في سجل المشروع على هذا الجهاز.'));
    const label=create('label',{},'المشروع النشط');
    const select=create('select',{id:'mohaiTeamProject','aria-label':'المشروع النشط'});
    label.append(select); card.append(label);
    const grid=create('div',{class:'mohai-stage-grid',id:'mohaiStageGrid'});
    STAGES.forEach((s,i)=>{
      const b=create('button',{type:'button',class:'mohai-stage-button','data-stage':s.id});
      b.append(create('span',{},s.icon),create('b',{},`${i+1}. ${s.title}`),create('small',{},'تشغيل هذه المرحلة'));
      b.addEventListener('click',()=>runStage(s));
      grid.append(b);
    });
    card.append(grid);
    const row=create('div',{class:'action-row'});
    const all=create('button',{type:'button',class:'go'},'بدء فريق الإنتاج بالتتابع');
    all.addEventListener('click',()=>{
      const p=currentProject();
      if(!p){status('اختر مشروعاً محفوظاً أولاً.');return;}
      const next=STAGES.find(s=>!p.memory?.productionStages?.[s.id]?.output);
      if(next) runStage(next); else status('اكتملت مراحل الفريق. يمكنك إعادة تشغيل أي مرحلة لمراجعتها وتحديثها.');
    });
    const exportBtn=create('button',{type:'button'},'تصدير ملف الإنتاج');
    exportBtn.addEventListener('click',()=>{
      const p=currentProject(); if(!p){status('اختر مشروعاً أولاً.');return;}
      const blob=new Blob([JSON.stringify(p,null,2)],{type:'application/json'});
      const url=URL.createObjectURL(blob),a=create('a',{href:url,download:`MohAI-${(p.name||'video-project').replace(/[^\w\u0600-\u06FF-]+/g,'-')}.json`});
      document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),1000);
    });
    row.append(all,exportBtn); card.append(row);
    card.append(create('div',{id:'mohaiTeamStatus',class:'free-note'},'جاهز. اختر مشروعاً وابدأ بمدير الإنتاج.'));
    card.append(create('h3',{},'سجل مراحل الفريق'));
    card.append(create('div',{id:'mohaiTeamLog'},''));
    const target=studio.querySelector('.panel-card');
    if(target) studio.insertBefore(card,target.nextSibling); else studio.prepend(card);
    select.addEventListener('change',renderStageLog);
    refreshSelect();
  };
  const css = `
    #mohaiVideoTeam{border-color:#247d80;background:linear-gradient(145deg,#102c39,#0c1b29)}
    #mohaiVideoTeam select{width:100%;min-height:44px;margin:8px 0 12px}
    .mohai-stage-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin:12px 0}
    .mohai-stage-button{display:flex;flex-direction:column;align-items:flex-start;gap:5px;text-align:start;padding:11px;border:1px solid var(--line);border-radius:13px;background:#142b3a;color:var(--ink);min-height:88px}
    .mohai-stage-button span{font-size:19px}.mohai-stage-button b{font-size:12px}.mohai-stage-button small{font-size:10px;color:var(--soft)}
    .mohai-stage-record{padding:10px;margin:7px 0;border:1px solid var(--line);border-radius:12px;background:#102333}
    .mohai-stage-record b{font-size:12px}.mohai-stage-record p{font-size:11px;line-height:1.7;color:var(--soft);white-space:pre-wrap}
    .mohai-stage-state{float:inline-end;font-size:10px;color:#65dfcf}
    @media(min-width:650px){.mohai-stage-grid{grid-template-columns:repeat(3,minmax(0,1fr))}}
  `;
  const install=()=>{
    if(!document.getElementById('mohaiTeamStyles')){const style=create('style',{id:'mohaiTeamStyles'});style.textContent=css;document.head.append(style);}
    buildUI();
    const save=$('saveProject');
    if(save) save.addEventListener('click',()=>setTimeout(refreshSelect,100));
    const open=$('bot');
    if(open) open.addEventListener('click',()=>setTimeout(refreshSelect,250));
    document.querySelectorAll('[data-t="studio"]').forEach(b=>b.addEventListener('click',()=>setTimeout(refreshSelect,100)));
    window.addEventListener('storage',refreshSelect);
  };
  if(document.readyState==='loading') document.addEventListener('DOMContentLoaded',install,{once:true});
  else install();
})();
