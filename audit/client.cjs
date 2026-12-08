const fs=require('fs');
const mc=require('D:/Codex/2026-11-23/folia/work/cross-version-26.3/client/node_modules/minecraft-protocol');
const nbt=require('D:/Codex/2026-11-23/folia/work/cross-version-26.3/client/node_modules/prismarine-nbt');
const client=mc.createClient({host:'127.0.0.1',port:25647,username:'FishProbe',version:'1.21.11',auth:'offline',hideErrors:true});
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const plain=x=>typeof x==='string'?x:Array.isArray(x)?x.map(plain).join(''):x&&typeof x==='object'?(x.text??x['']??'')+plain(x.extra??''):'';
const lines=[],hud=[],titles=[],titlePackets=[],sounds=new Set();let sequence=0,play=false,pitch=35,shift=false,raised=false;
client.on('position',p=>{client.write('teleport_confirm',{teleportId:p.teleportId});});
client.on('system_chat',p=>{const decoded=nbt.simplify(p.content);const text=plain(decoded);lines.push(text);console.log(text);});
function look(){client.write('look',{yaw:0,pitch,flags:{onGround:true,horizontalCollision:false}});}
function use(){client.write('use_item',{hand:0,sequence:++sequence,rotation:{x:0,y:pitch}});}
function sneak(value){if(shift===value)return;shift=value;client.write('player_input',{inputs:{shift:value}});}
client.on('packet',(data,meta)=>{
 if(meta.name==='sound_effect'||meta.name==='entity_sound_effect')sounds.add(JSON.stringify(data.sound));
 if(meta.name==='set_title_text'||meta.name.includes('subtitle')){const decoded=nbt.simplify(data.text??data.content??{});const subtitle=plain(decoded);titles.push(subtitle);titlePackets.push({packet:meta.name,decoded});console.log('HUD_TITLE',meta.name,subtitle);}
 if(!meta.name.includes('action_bar'))return;
 const text=plain(nbt.simplify(data.text??data.content??{}));hud.push(text);
 if(play){
  const code=[...text].map(c=>c.charCodeAt(0)).find(c=>c>=0xE500&&c<0xE500+105);
  if(code!==undefined){const kind=Math.floor((code-0xE500)/21);if(kind===0){pitch=-35;look();}else if(kind===1)sneak(false);else if(kind===2)use();return;}else if(!raised&&pitch!==35){pitch=35;look();}
  if(text.includes('\uE140'))sneak(true);
  if(text.includes('\uE141'))sneak(false);
  if(text.includes('\uE143')||text.includes('\uE144')){pitch=-40;raised=true;sneak(false);look();}
 }
});
async function until(test,label,timeout=15000){const start=Date.now();while(!test()){if(Date.now()-start>timeout)throw new Error('timeout '+label);await sleep(100);}}
async function command(text,marker,timeout=15000){const before=lines.length;client.chat(text);if(marker)await until(()=>lines.slice(before).some(x=>x.includes(marker)),marker,timeout);}
client.on('login',async()=>{
 let result={pass:false};const timer=setInterval(()=>{if(play)look();},200);
 try{
  await sleep(3500);
  if(process.argv[3]==='resume'){
   await command('/fa reward','REWARD_PASS');await command('/fa records','RECORD_TEST_SENT');await command('/fa counttest','COUNT_TEST_SENT');await sleep(1500);
   if(lines.some(x=>x.includes('首次钓获')))throw new Error('first catch repeated after restart');
   if(lines.some(x=>x.includes('刷新')&&x.includes('纪录')&&x.includes('纪录测试鱼')))throw new Error('world record lost after restart');
   if(lines.some(x=>x.includes('CountProbe')&&x.includes('100次')))throw new Error('count milestone repeated after restart');
   result={pass:true,firstCatchPersisted:true,worldRecordPersisted:true,countMilestonePersisted:true,lines};return;
  }
  await command('/fa core','CORE_PASS',45000);
  await command('/fa reward','REWARD_PASS');await sleep(1000);
  if(!titles.some(x=>/[⭑⭒].*·.*(?:kg|g).*·.*(?:mm|cm|m)/.test(x)))throw new Error('reward missing stars and measurements');
  if(!titlePackets.some(x=>x.packet==='set_title_text'&&JSON.stringify(x.decoded).includes('cloudx_fishing:prompt_small')))throw new Error('reward font missing');
  if(!lines.some(x=>x.includes('首次钓获')))throw new Error('missing first catch announcement');
  const broadcasts=lines.filter(x=>x.includes('钓获了'));if(broadcasts.length!==2)throw new Error('broadcast count '+broadcasts.length);
  await command('/fa records','RECORD_TEST_SENT');await until(()=>lines.filter(x=>x.includes('刷新')&&x.includes('纪录')).length===2,'two strict world records');
  await sleep(300);if(lines.filter(x=>x.includes('首次钓获')).length!==1)throw new Error('first catch repeated');
  if(!lines.some(x=>x.includes('FishProbe 使用钻石路亚竿，钓获了')))throw new Error('rod identity absent from broadcast');
  await command('/fa counttest','COUNT_TEST_SENT');await until(()=>lines.some(x=>x.includes('CountProbe')&&x.includes('100次')),'100 catch milestone');await sleep(300);
  if(lines.filter(x=>x.includes('CountProbe')&&x.includes('100次')).length!==1)throw new Error('count milestone repeated');
  await command('/fa economy','REAL_ECONOMY_PASS');
  await command('/fa setup','SETUP_READY');await command('/fa ready','READY');pitch=35;look();await sleep(500);
  await command('/fa cancelcast','CANCEL_MODE');use();await sleep(800);await command('/fa stats','uses=100 bait=64 active=0');
  await command('/fa normal','NORMAL_MODE');await command('/fa nobait','NO_OFFHAND_BAIT');use();await sleep(500);await command('/fa active','ACTIVE 0');
  await command('/fa vanilla','VANILLA_ROD');const mark=lines.length;use();await until(()=>lines.slice(mark).some(x=>x.includes('请将鱼饵放在副手')),'vanilla rod requires offhand bait');
  await command('/fa ready','READY');await command('/fa vanilla','VANILLA_ROD');use();await sleep(600);await command('/fa stats','uses=100 bait=64 active=0');use();await sleep(500);
  await command('/fa audio','AUDIO_18_SENT');await sleep(300);
  const audioActions=['cast','water_entry','wait','bite','reel','twitch','release','run','strain','timing_hit','timing_miss','progress','landing','line_break','escape','retrieve','catch_success','rare_catch','wheel_fast','line_creak'];
  for(const key of audioActions)if(![...sounds].some(x=>x.includes('cloudx_fishing:'+key)))throw new Error('audio packet missing '+key);
  await command('/fa ready','READY');pitch=35;look();await sleep(500);play=true;const castStarted=Date.now(),castLineStart=lines.length,castTitleStart=titles.length;use();await sleep(100);await command('/fa clickspam','CLICK_SPAM_PASS');await sleep(300);await command('/fa nativeprobe','NATIVE_BLOCK_PASS');await command('/fa baitcancel','BAIT_CANCEL_PASS');
  await until(()=>hud.some(x=>[...x].some(c=>c.charCodeAt(0)>=0xE000&&c.charCodeAt(0)<=0xE014)),'plugin game begins',40000);await command('/fa movement','MOVEMENT_PASS');
  await until(()=>raised,'real BITE and game landing',65000);
  await until(()=>titles.slice(castTitleStart).some(x=>x.startsWith('钓获 ')),'natural catch',5000);play=false;
  const catchElapsedMs=Date.now()-castStarted;if(catchElapsedMs<9800||catchElapsedMs>65000)throw new Error('catch timing '+catchElapsedMs);
  await command('/fa verifycatch','CATCH_CHECK_PASS');await command('/fa stats','bait=63 active=0');
  pitch=35;look();use();await sleep(500);await command('/fa retireprobe','RETIRED_NATIVE_PASS');client.write('held_item_slot',{slotId:1});await sleep(300);await command('/fa active','ACTIVE 0');
  if(hud.at(-1)!=='')throw new Error('HUD remains after unequip');
  await command('/fa menu');await sleep(300);client.write('close_window',{windowId:1});
  await command('/cf reload','重载完成');
  if(!titlePackets.some(x=>x.packet.includes('subtitle')&&JSON.stringify(x.decoded).includes('cloudx_fishing:prompt_small')))throw new Error('small operation font missing');
  result={pass:true,singleFish3SecondEstimate:true,rightClickSpamBlocked:true,rewardDetails:true,broadcasts,firstCatchOnce:true,strictWorldRecords:2,naturalBiteAndCatch:true,catchElapsedMs,ordinaryRodBaitGate:true,audioActionsReceived:20,hudFrames:[...new Set(hud)],sounds:[...sounds],titles,lines};
 }catch(error){result.error=String(error);result.lines=lines;result.hudFrames=[...new Set(hud)];console.error(error);}
 finally{clearInterval(timer);fs.writeFileSync(process.argv[2],JSON.stringify(result,null,2));client.end('complete');setTimeout(()=>process.exit(result.pass?0:1),500);}
});
client.on('error',e=>console.error(e));setTimeout(()=>process.exit(2),150000).unref();
