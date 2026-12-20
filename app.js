(() => {
  "use strict";
  const LOW = [697, 770, 852, 941];
  const HIGH = [1209, 1336, 1477, 1633];
  const KEYS = [["1","2","3","A"],["4","5","6","B"],["7","8","9","C"],["*","0","#","D"]];
  const $ = id => document.getElementById(id);
  const startBtn=$("startBtn"), stopBtn=$("stopBtn"), statusPill=$("statusPill"), statusText=$("statusText");
  const mainState=$("mainState"), errorMessage=$("errorMessage"), digitsBox=$("digits"), digitCount=$("digitCount");
  const copyBtn=$("copyBtn"), clearBtn=$("clearBtn"), meterFill=$("meterFill"), signalValue=$("signalValue");
  const signalLabel=$("signalLabel"), visualizer=$("visualizer");
  let stream=null,audioContext=null,source=null,analyser=null,rafId=null,samples=null,detected="";
  let lastCandidate=null,candidateSince=0,lastAcceptedAt=0,candidateEmitted=false,running=false;
  const WINDOW_SIZE=2048,HOLD_MS=65,REFRACTORY_MS=115;
  function goertzelPower(data,sampleRate,frequency){
    const omega=2*Math.PI*frequency/sampleRate,coeff=2*Math.cos(omega);let q0,q1=0,q2=0;
    for(let i=0;i<data.length;i++){q0=coeff*q1-q2+data[i];q2=q1;q1=q0;}
    return q1*q1+q2*q2-coeff*q1*q2;
  }
  function strongest(data,frequencies,sampleRate){
    const powers=frequencies.map(f=>goertzelPower(data,sampleRate,f));let index=0;
    for(let i=1;i<powers.length;i++)if(powers[i]>powers[index])index=i;
    const sorted=[...powers].sort((a,b)=>b-a);return{index,power:powers[index],ratio:sorted[1]>0?sorted[0]/sorted[1]:Infinity};
  }
  function decode(data,sampleRate){
    let mean=0;for(let i=0;i<data.length;i++)mean+=data[i];mean/=data.length;
    const centered=new Float32Array(data.length);let rms=0;
    for(let i=0;i<data.length;i++){centered[i]=data[i]-mean;rms+=centered[i]*centered[i];}
    rms=Math.sqrt(rms/data.length);if(rms<0.006)return{key:null,rms};
    const low=strongest(centered,LOW,sampleRate),high=strongest(centered,HIGH,sampleRate);
    if(low.ratio<2||high.ratio<2||low.power<1e-3||high.power<1e-3)return{key:null,rms};
    return{key:KEYS[low.index][high.index],rms};
  }
  function renderDigits(){
    digitsBox.replaceChildren();
    if(!detected){const placeholder=document.createElement("span");placeholder.className="placeholder";placeholder.textContent="ستظهر الأرقام هنا...";digitsBox.append(placeholder);}
    else for(const char of detected){const item=document.createElement("span");item.className="digit";item.textContent=char;digitsBox.append(item);}
    digitCount.textContent=`${detected.length} ${detected.length===1?"رقم":"أرقام"}`;
    copyBtn.disabled=!detected;clearBtn.disabled=!detected;
  }
  function acceptKey(key,now){if(!key||now-lastAcceptedAt<REFRACTORY_MS)return;detected+=key;lastAcceptedAt=now;renderDigits();}
  function updateSignal(rms){const level=Math.min(100,Math.round(rms*900));meterFill.style.width=`${level}%`;signalValue.textContent=`${level}%`;signalLabel.textContent=level>18?"يتم التقاط صوت":"الإشارة منخفضة";}
  function loop(){
    if(!running||!analyser)return;analyser.getFloatTimeDomainData(samples);
    const now=performance.now(),result=decode(samples,audioContext.sampleRate);updateSignal(result.rms);
    if(result.key){
      if(lastCandidate!==result.key){lastCandidate=result.key;candidateSince=now;candidateEmitted=false;}
      else if(!candidateEmitted&&now-candidateSince>=HOLD_MS){acceptKey(result.key,now);candidateEmitted=true;}
    }else{lastCandidate=null;candidateSince=0;candidateEmitted=false;}
    rafId=requestAnimationFrame(loop);
  }
  async function start(){
    errorMessage.textContent="";
    if(!navigator.mediaDevices?.getUserMedia){errorMessage.textContent="المتصفح لا يدعم الوصول إلى الميكروفون. افتح الموقع عبر HTTPS أو جرّبه بمتصفح حديث.";return;}
    try{
      stream=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:false,noiseSuppression:false,autoGainControl:false},video:false});
      const AudioContextClass=window.AudioContext||window.webkitAudioContext;
      if(!AudioContextClass)throw new Error("AUDIO_UNSUPPORTED");
      audioContext=new AudioContextClass();await audioContext.resume();
      source=audioContext.createMediaStreamSource(stream);analyser=audioContext.createAnalyser();
      analyser.fftSize=WINDOW_SIZE;analyser.smoothingTimeConstant=0;source.connect(analyser);samples=new Float32Array(analyser.fftSize);
      running=true;startBtn.disabled=true;stopBtn.disabled=false;statusPill.classList.add("live");
      statusText.textContent="يستمع الآن";mainState.textContent="يستمع إلى النغمات...";visualizer.classList.add("active");
      signalLabel.textContent="قرّب الهاتف الثاني من الميكروفون";loop();
    }catch(error){
      let message="تعذّر تشغيل الميكروفون.";
      if(error?.name==="NotAllowedError"||error?.name==="PermissionDeniedError")message="لم يتم منح إذن الميكروفون. اسمح للموقع باستخدام الميكروفون ثم حاول مجدداً.";
      else if(error?.name==="NotFoundError")message="لم يتم العثور على ميكروفون متاح على هذا الجهاز.";
      else if(error?.name==="NotReadableError")message="الميكروفون مستخدم من تطبيق آخر أو غير متاح حالياً.";
      else if(error?.message==="AUDIO_UNSUPPORTED")message="هذا المتصفح لا يدعم Web Audio API.";
      errorMessage.textContent=message;await stop();
    }
  }
  async function stop(){
    running=false;if(rafId)cancelAnimationFrame(rafId);rafId=null;
    if(stream)stream.getTracks().forEach(track=>track.stop());stream=null;
    if(audioContext&&audioContext.state!=="closed"){try{await audioContext.close();}catch(_){}}
    audioContext=null;source=null;analyser=null;samples=null;startBtn.disabled=false;stopBtn.disabled=true;
    statusPill.classList.remove("live");statusText.textContent="متوقف";mainState.textContent="تم إيقاف الاستماع";
    visualizer.classList.remove("active");meterFill.style.width="0%";signalValue.textContent="—";
    signalLabel.textContent="تم إيقاف الميكروفون";lastCandidate=null;candidateEmitted=false;
  }
  startBtn.addEventListener("click",start);stopBtn.addEventListener("click",stop);
  clearBtn.addEventListener("click",()=>{detected="";lastAcceptedAt=0;renderDigits();});
  copyBtn.addEventListener("click",async()=>{
    if(!detected)return;
    try{await navigator.clipboard.writeText(detected);copyBtn.textContent="تم النسخ ✓";}
    catch(_){copyBtn.textContent="تعذّر النسخ";}
    setTimeout(()=>copyBtn.textContent="نسخ الأرقام",1400);
  });
  window.addEventListener("pagehide",()=>{if(stream)stream.getTracks().forEach(track=>track.stop());});
  renderDigits();
})();