const video=document.querySelector("#camera"),startBtn=document.querySelector("#start"),snapBtn=document.querySelector("#snap"),resetBtn=document.querySelector("#reset"),exportBtn=document.querySelector("#export");
const countEl=document.querySelector("#count"),angleEl=document.querySelector("#angleName"),instruction=document.querySelector("#instruction"),progress=document.querySelector("#progress"),sessionInfo=document.querySelector("#sessionInfo"),cameraState=document.querySelector("#cameraState");
const ringNames=["MIDDLE ORBIT","UPPER ORBIT","LOWER ORBIT"];
const angles=[];
for(let ring=0;ring<3;ring++){
  for(let step=0;step<12;step++){
    const direction=step===0?"FRONT":step===3?"RIGHT":step===6?"BACK":step===9?"LEFT":"ANGLE "+String(step+1).padStart(2,"0");
    angles.push({name:ringNames[ring]+" "+direction,slug:ringNames[ring].toLowerCase().replaceAll(" ","-")+"-"+String(step+1).padStart(2,"0"),tip:ring===0?"Keep the camera at the object's middle height. Move 30° around the object.":ring===1?"Raise the camera and tilt slightly down. Move 30° around the object.":"Lower the camera safely and tilt slightly up. Move 30° around the object."});
  }
}
angles.push(
  {name:"TOP VIEW",slug:"top-view",tip:"Capture the top surface from above."},
  {name:"BOTTOM DETAIL",slug:"bottom-detail",tip:"If safe, capture visible underside details without moving the object."},
  {name:"DETAIL FRONT",slug:"detail-front",tip:"Move closer for a sharp front detail."},
  {name:"DETAIL RIGHT",slug:"detail-right",tip:"Move closer for a sharp right-side detail."},
  {name:"DETAIL BACK",slug:"detail-back",tip:"Move closer for a sharp back detail."},
  {name:"DETAIL LEFT",slug:"detail-left",tip:"Move closer for a sharp left detail."}
);
let stream=null,shots=[];
function refresh(){const next=angles[shots.length];countEl.textContent=shots.length+" / "+angles.length;angleEl.textContent=next?next.name:"CAPTURE COMPLETE";progress.style.width=(shots.length/angles.length*100)+"%";sessionInfo.textContent=shots.length?shots.length+" photos captured. Aim for sharp, overlapping images with the object kept still.":"No photos captured yet.";snapBtn.disabled=!stream||shots.length>=angles.length;exportBtn.disabled=!shots.length;}
function stopCamera(){if(stream){stream.getTracks().forEach(track=>track.stop());stream=null;}video.srcObject=null;snapBtn.disabled=true;}
async function start(){
  startBtn.disabled=true;cameraState.textContent="CHECKING CAMERA";instruction.textContent="Waiting for Android camera permission...";
  if(!window.isSecureContext){cameraState.textContent="SECURE CONNECTION REQUIRED";instruction.textContent="Open STARK HOLO using its HTTPS GitHub Pages address.";startBtn.disabled=false;return;}
  if(!navigator.mediaDevices||!navigator.mediaDevices.getUserMedia){cameraState.textContent="CAMERA API UNAVAILABLE";instruction.textContent="This browser/WebView does not expose camera access. Update Android System WebView and Chrome, then reopen STARK HOLO.";startBtn.disabled=false;return;}
  try{
    try{
      stream=await navigator.mediaDevices.getUserMedia({audio:false,video:{facingMode:{ideal:"environment"},width:{ideal:1280},height:{ideal:720}}});
    }catch(firstError){
      stream=await navigator.mediaDevices.getUserMedia({audio:false,video:true});
    }
    video.setAttribute("playsinline","");video.muted=true;video.autoplay=true;video.srcObject=stream;
    await video.play();
    const track=stream.getVideoTracks()[0];
    cameraState.textContent="REAR CAMERA READY";
    instruction.textContent="Camera connected. "+(track&&track.label?track.label:"Ready to capture")+". Keep about 70% overlap between neighboring views.";
    startBtn.textContent="CAMERA READY";startBtn.disabled=true;
    if(track)track.addEventListener("ended",()=>{stopCamera();cameraState.textContent="CAMERA STOPPED";startBtn.textContent="RETRY CAMERA";startBtn.disabled=false;refresh();});
    refresh();
  }catch(e){
    stopCamera();cameraState.textContent="CAMERA ERROR";startBtn.textContent="RETRY CAMERA";startBtn.disabled=false;
    const messages={NotAllowedError:"Camera permission was denied. Allow Camera for STARK HOLO in Android Settings, then tap Retry Camera.",NotFoundError:"No camera was found on this device.",NotReadableError:"The camera is busy in another app. Close other camera apps and retry.",OverconstrainedError:"The requested camera mode is unavailable. Retry to use the default camera."};
    instruction.textContent=(messages[e.name]||"Could not start camera ("+e.name+"). "+e.message)+" If permission is already allowed, update Android System WebView and Chrome.";
  }
}
function capture(){if(!stream||video.readyState<2||shots.length>=angles.length)return;const canvas=document.createElement("canvas");canvas.width=video.videoWidth;canvas.height=video.videoHeight;canvas.getContext("2d").drawImage(video,0,0);canvas.toBlob(blob=>{if(!blob)return;const angle=angles[shots.length];shots.push({name:String(shots.length+1).padStart(2,"0")+"-"+angle.slug+".jpg",blob});refresh();}, "image/jpeg",.94);}
async function exportSet(){if(!shots.length)return;if(!window.JSZip){instruction.textContent="Photo package tool did not load. Check your internet connection and retry.";return;}exportBtn.disabled=true;exportBtn.textContent="PREPARING...";try{const zip=new JSZip();const folder=zip.folder("STARK-HOLO-CAPTURE");shots.forEach(s=>folder.file(s.name,s.blob));folder.file("capture-info.txt","STARK HOLO multi-angle capture\nPhotos: "+shots.length+"\nCaptured: "+new Date().toISOString()+"\n\nCapture plan: three 12-view orbit rings (middle, upper and lower), plus top, underside and detail views.\n\nThis ZIP contains photos only; it is not a reconstructed 3D model. Keep the object still, use diffuse lighting, avoid reflective/transparent surfaces, and maintain about 70% overlap between adjacent views.");const blob=await zip.generateAsync({type:"blob"});const url=URL.createObjectURL(blob),a=document.createElement("a");a.href=url;a.download="STARK-HOLO-Capture-Set.zip";a.click();setTimeout(()=>URL.revokeObjectURL(url),1500);exportBtn.textContent="EXPORTED";instruction.textContent="Photo set exported. The ZIP is ready for a compatible reconstruction engine.";}catch(e){instruction.textContent="Export failed: "+e.message;exportBtn.textContent="EXPORT PHOTO SET";exportBtn.disabled=false;}}
function reset(){shots=[];refresh();exportBtn.textContent="EXPORT PHOTO SET";instruction.textContent="Capture the middle orbit first, then the upper and lower orbits. Keep adjacent views overlapping.";}
startBtn.addEventListener("click",start);snapBtn.addEventListener("click",capture);resetBtn.addEventListener("click",reset);window.addEventListener("pagehide",stopCamera);document.addEventListener("visibilitychange",()=>{if(document.hidden)stopCamera();});refresh();