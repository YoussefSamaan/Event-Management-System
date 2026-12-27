const $ = selector => document.querySelector(selector);
const filters = $('#filters'), result = $('#result'), create = $('#create'), dialog = $('dialog');
const venues = {BellCentre:'Bell Centre',PlaceDesArts:'Place des Arts',OlympicStadium:'Olympic Stadium',ParcJeanDrapeau:'Parc Jean-Drapeau'};
for (const [key,label] of Object.entries(venues)) {
  create.elements.place.add(new Option(label,key));
  filters.elements.exclude.add(new Option('Except '+label,key));
}
for (const [type,rate] of Object.entries({Concert:20,Gala:15,Screening:10,Workshop:25})) {
  $('#rates .pair').insertAdjacentHTML('beforeend', '<label>'+type+' (%)<input type="number" min="0" max="100" required step=".01" name="'+type+'" value="'+rate+'"></label>');
}
let selected, sequence = 0, timer, hideNotice;
function message(text) {
  const output = $('output');
  (dialog.open?dialog:document.body).append(output);
  output.textContent = text;
  output.hidden = false;
  clearTimeout(hideNotice);
  hideNotice = setTimeout(()=>output.hidden=true,4000);
}
function choose(id) {
  selected=id;
  const template = $('#detail'+id);
  $('aside').replaceChildren(...(template ? [template.content.cloneNode(true)] : []));
  $('aside').hidden = !template;
  document.querySelectorAll('.event').forEach(b=>b.setAttribute('aria-pressed', b.dataset.id===id));
}
const checked = () => [...document.querySelectorAll('.list input:checked')];
function count() {
  const n=checked().length;
  $('#group').disabled=n<2;
  $('#group').textContent=n?'Group as festival ('+n+')':'Group as festival';
}
async function load(form) {
  const serial=++sequence;
  const data=new URLSearchParams(new FormData(filters));
  if(form) {
    const fields=new FormData(form);
    for (const [k,v] of fields) data.set(k,v);
    data.set('action',form.id);
    data.set('ids',form.id==='bundle'?checked().map(el=>el.value).join(','):fields.getAll('required').join(','));
    form.querySelector('button').disabled=true;
  }
  try {
    const response=await fetch('/schedule',{method:'POST',body:data});
    const html=await response.text();
    if (serial!==sequence) return;
    if (!response.ok) {message(html);return;}
    result.innerHTML=html;
    choose($('#detail'+selected)?selected:$('.event')?.dataset.id);
    count();
    if(form) {
      if (dialog.open) dialog.close();
      if (form.id==='create'||form.id==='bundle') form.reset();
      message('Changes saved');
    }
  } catch {message('Cannot reach the local planner. Check that the server is running.');}
  finally {if(form) form.querySelector('button').disabled=false;}
}
function updateFields() {
  const kind=create.elements.kind.value;
  const fieldset=$('#create fieldset');
  fieldset.hidden=fieldset.disabled=kind==='ComingSoon';
  for(const [field,type] of [['artist','Concert'],['rating','Screening']]){
    const control=create.elements[field];
    control.parentElement.hidden=control.disabled=type!==kind;
  }
}
function openForm(id) {
  for(const form of dialog.querySelectorAll('form')) form.hidden=form.id!==id;
  $('dialog h2').textContent={rates:'Profit rates',create:'Add event',bundle:'Festival pass'}[id];
  if (id==='rates') {
    for (const rate of result.querySelectorAll('[data-rate]')) {
      $('#rates').elements[rate.dataset.rate].value = rate.value;
    }
  }
  updateFields();
  dialog.showModal();
}
create.elements.kind.onchange=updateFields;
document.querySelectorAll('[data-open]').forEach(b=>b.onclick=()=>openForm(b.dataset.open));
$('#group').onclick=()=>{
  const total=checked().reduce((sum,node)=>sum+Number(node.dataset.price),0);
  $('#bundle p').textContent='Separate tickets $'+total.toFixed(2)+' · 80% off · Pass $'+(total*.2).toFixed(2);
  openForm('bundle');
};
$('#close').onclick=()=>dialog.close();
dialog.onclose=()=>{ $('output').hidden=true; document.body.append($('output')); };
dialog.onclick=e=>{
  const r=dialog.getBoundingClientRect();
  if(e.target===dialog && (e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom))dialog.close();
};
result.onchange=count;
result.onclick=e=>{
  const button=e.target.closest('.event');
  if(button){
    choose(button.dataset.id);
    if(matchMedia('(max-width:850px)').matches) $('aside').scrollIntoView({block:'start'});
  }
};
document.onsubmit=e=>{e.preventDefault();clearTimeout(timer);load(e.target===filters?null:e.target);};
filters.oninput=()=>{clearTimeout(timer);timer=setTimeout(()=>load(),200);};
filters.onreset=()=>{clearTimeout(timer);timer=setTimeout(()=>load(),0);};
load();
