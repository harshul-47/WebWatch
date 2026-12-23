const $=id=>document.getElementById(id);
let csrf, signingUp=false, selected=null, account=null, refreshing=false;
async function token(){csrf=await fetch('/api/csrf').then(r=>r.json());}
async function api(path,method='GET',data){
 const headers={};if(method!=='GET'){if(!csrf)await token();headers[csrf.headerName]=csrf.token;}
 if(data instanceof URLSearchParams)headers['Content-Type']='application/x-www-form-urlencoded';
 else if(data!==undefined)headers['Content-Type']='application/json';
 const r=await fetch('/api/'+path,{method,headers,body:data===undefined?undefined:data instanceof URLSearchParams?data:JSON.stringify(data)});
 if(!r.ok)throw new Error(({400:'Please check the input.',401:'Sign in or check your credentials.',403:'Session expired. Refresh the page.',404:'Monitor not found.',409:'Account or monitor limit reached.',429:'Too many attempts. Try again in a minute.'})[r.status]||'Request failed ('+r.status+')');
 return r.status===204||r.status===201&&r.headers.get('content-length')==='0'?null:(r.headers.get('content-type')||'').includes('json')?r.json():null;
}
function node(tag,text,cls){const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(cls)n.className=cls;return n;}
function button(text,fn){const n=node('button',text);n.onclick=fn;return n;}
function status(msg){$('message').textContent=msg;}
function setAuth(value){account=value;$('auth').hidden=!!value;$('dash').hidden=!value;$('logout').hidden=!value;if(value){$('account').textContent=value.email;load();}}
$('toggle').onclick=()=>{signingUp=!signingUp;$('authTitle').textContent=$('authSubmit').textContent=signingUp?'Create account':'Sign in';$('toggle').textContent=signingUp?'Already have an account? Sign in':'Create an account';$('authMessage').textContent=signingUp?'Use at least 12 characters.':'';};
$('authForm').onsubmit=async e=>{e.preventDefault();const fd=new FormData(e.target),email=fd.get('email'),password=fd.get('password');try{await token();if(signingUp)await api('register','POST',{email,password});await api('login','POST',new URLSearchParams({username:email,password}));await token();setAuth(await api('me'));e.target.reset();}catch(err){$('authMessage').textContent=err.message;}};
$('logout').onclick=async()=>{try{await api('logout','POST');csrf=null;selected=null;$('detail').hidden=true;setAuth(null);await token();}catch(err){status(err.message);}};
$('addButton').onclick=()=>$('addPanel').hidden=!$('addPanel').hidden;
$('addForm').onsubmit=async e=>{e.preventDefault();const fd=new FormData(e.target);try{await api('monitors','POST',{name:fd.get('name'),url:fd.get('url'),intervalSeconds:Number(fd.get('interval')),authorized:fd.get('authorized')==='on'});e.target.reset();$('addPanel').hidden=true;status('Monitor created. Waiting for first check.');await load();}catch(err){status(err.message);}};
$('refresh').onclick=load;
async function load(){if(!account||refreshing)return;refreshing=true;try{
 const list=await api('monitors');$('total').textContent=list.length;$('up').textContent=list.filter(m=>m.enabled&&m.status==='UP').length;$('down').textContent=list.filter(m=>m.enabled&&m.status==='DOWN').length;
 const vals=list.filter(m=>m.enabled&&m.last_latency_ms!=null).map(m=>m.last_latency_ms);$('latency').textContent=vals.length?Math.round(vals.reduce((a,b)=>a+b,0)/vals.length)+' ms':'—';
 const host=$('monitors');host.replaceChildren();if(!list.length)host.append(node('p','No monitors yet. Add your first public endpoint.','muted'));
 for(const m of list){const row=node('div',undefined,'monitor');const info=node('div');info.append(node('strong',m.name),node('small',m.target_url));const state=node('span',m.enabled?m.status:'PAUSED','status '+(m.enabled?m.status:''));const stats=node('small',(m.last_latency_ms==null?'—':m.last_latency_ms+' ms')+' · '+(m.uptime_24h==null?'—':m.uptime_24h+'% recorded uptime'));const actions=node('div',undefined,'actions');
 actions.append(button('Details',()=>{selected=m;details();}),button(m.enabled?'Pause':'Resume',async()=>{try{await api('monitors/'+m.id,'PATCH',{enabled:!m.enabled});await load();}catch(e){status(e.message);}}),button('Delete',async()=>{if(!confirm('Delete this monitor and its history?'))return;try{await api('monitors/'+m.id,'DELETE');if(selected?.id===m.id){selected=null;$('detail').hidden=true;}await load();}catch(e){status(e.message);}}));row.append(info,state,stats,actions);host.append(row);}
 if(selected)await details();
 }catch(err){status(err.message);}finally{refreshing=false;}}
async function details(){const m=selected;if(!m)return;try{const [checks,incidents]=await Promise.all([api('monitors/'+m.id+'/checks'),api('monitors/'+m.id+'/incidents')]);if(selected?.id!==m.id)return;$('detail').hidden=false;$('detailName').textContent=m.name;const hist=$('history');hist.replaceChildren();for(const c of checks.slice(0,20)){const line=node('div',undefined,'line');line.append(node('span',new Date(c.checked_at).toLocaleString()),node('span',(c.http_status??c.error_code??'—')+' · '+c.latency_ms+' ms · '+c.outcome,c.outcome));hist.append(line);}if(!checks.length)hist.append(node('p','No checks recorded yet.','muted'));const inc=$('incidents');inc.replaceChildren();for(const i of incidents){const row=node('div',undefined,'line');row.append(node('span',new Date(i.opened_at).toLocaleString()+' · '+i.reason),node('span',i.resolved_at?'Recovered '+ new Date(i.resolved_at).toLocaleString():'Active',i.resolved_at?'UP':'DOWN'));inc.append(row);}if(!incidents.length)inc.append(node('p','No recorded incidents.','muted'));}catch(e){status(e.message);}}
(async()=>{try{await token();setAuth(await api('me'));}catch{setAuth(null);}})();setInterval(load,15000);
