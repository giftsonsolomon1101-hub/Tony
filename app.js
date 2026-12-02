import * as THREE from "https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.module.js";
import { GLTFLoader } from "https://cdn.jsdelivr.net/npm/three@0.160.0/examples/jsm/loaders/GLTFLoader.js";
import { FilesetResolver, HandLandmarker } from "https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14";

const video=document.querySelector("#camera"), handCanvas=document.querySelector("#hands"), hctx=handCanvas.getContext("2d");
const statusEl=document.querySelector("#status"), dot=document.querySelector("#dot"), gestureEl=document.querySelector("#gesture"), hintEl=document.querySelector("#hint");
const startBtn=document.querySelector("#start"), resetBtn=document.querySelector("#reset");
const importBtn=document.querySelector("#importModel"), modelInput=document.querySelector("#modelFile"), objectName=document.querySelector("#objectName");
let handLandmarker,stream,lastVideoTime=-1,lastPinch=null,currentScale=1,exploded=0,targetRotY=0,targetRotX=0;
const renderer=new THREE.WebGLRenderer({canvas:document.querySelector("#three"),alpha:true,antialias:true});
renderer.setPixelRatio(Math.min(devicePixelRatio,2));renderer.setSize(innerWidth,innerHeight);renderer.setClearColor(0x000000,0);
const scene=new THREE.Scene(),camera3d=new THREE.PerspectiveCamera(42,innerWidth/innerHeight,.1,100);camera3d.position.set(0,0,7);
scene.add(new THREE.AmbientLight(0x9ceeff,1.6));
const key=new THREE.DirectionalLight(0x69eaff,2.3);key.position.set(3,4,5);scene.add(key);
const rim=new THREE.PointLight(0x267dff,18,15);rim.position.set(-3,-2,3);scene.add(rim);
const root=new THREE.Group();scene.add(root);
const cyan=new THREE.MeshStandardMaterial({color:0x28dff5,metalness:.65,roughness:.24,emissive:0x063746});
const blue=new THREE.MeshStandardMaterial({color:0x2879ad,metalness:.55,roughness:.3,emissive:0x061d3c});
const white=new THREE.MeshStandardMaterial({color:0xc5faff,metalness:.35,roughness:.22,emissive:0x12333b});
const parts=[];
let importedModel=null, importedMeshes=[];
const gltfLoader=new GLTFLoader();
function addPart(g,m,pos,dir){const mesh=new THREE.Mesh(g,m);mesh.position.set(...pos);mesh.userData.home=new THREE.Vector3(...pos);mesh.userData.dir=new THREE.Vector3(...dir);root.add(mesh);parts.push(mesh);}
addPart(new THREE.BoxGeometry(1.55,1.05,.72),blue,[0,0,0],[0,0,0]);
addPart(new THREE.BoxGeometry(.48,.48,.82),cyan,[-1.12,0,0],[-1,0,0]);
addPart(new THREE.BoxGeometry(.48,.48,.82),cyan,[1.12,0,0],[1,0,0]);
addPart(new THREE.BoxGeometry(.42,.42,.7),white,[0,.88,0],[0,1,0]);
addPart(new THREE.BoxGeometry(.42,.42,.7),white,[0,-.88,0],[0,-1,0]);
addPart(new THREE.BoxGeometry(.5,.25,.45),cyan,[0,0,.62],[0,0,1]);
addPart(new THREE.BoxGeometry(.5,.25,.45),cyan,[0,0,-.62],[0,0,-1]);
const outline=new THREE.Mesh(new THREE.EdgesGeometry(new THREE.BoxGeometry(3.2,2.55,1.8)),new THREE.LineBasicMaterial({color:0x3beaff,transparent:true,opacity:.3}));root.add(outline);
function resize(){renderer.setSize(innerWidth,innerHeight);camera3d.aspect=innerWidth/innerHeight;camera3d.updateProjectionMatrix();handCanvas.width=Math.floor(innerWidth*devicePixelRatio);handCanvas.height=Math.floor(innerHeight*devicePixelRatio);handCanvas.style.width=innerWidth+"px";handCanvas.style.height=innerHeight+"px";hctx.setTransform(devicePixelRatio,0,0,devicePixelRatio,0,0);}
addEventListener("resize",resize);resize();
function distance(a,b){return Math.hypot(a.x-b.x,a.y-b.y);}
function drawHands(landmarks){hctx.clearRect(0,0,innerWidth,innerHeight);if(!landmarks)return;const links=[[0,1],[1,2],[2,3],[3,4],[0,5],[5,6],[6,7],[7,8],[5,9],[9,10],[10,11],[11,12],[9,13],[13,14],[14,15],[15,16],[13,17],[17,18],[18,19],[19,20],[0,17]];for(const hand of landmarks){hctx.lineWidth=2;hctx.strokeStyle="#55eaff";hctx.shadowColor="#55eaff";hctx.shadowBlur=8;for(const [a,b] of links){hctx.beginPath();hctx.moveTo((1-hand[a].x)*innerWidth,hand[a].y*innerHeight);hctx.lineTo((1-hand[b].x)*innerWidth,hand[b].y*innerHeight);hctx.stroke();}for(const p of hand){hctx.beginPath();hctx.arc((1-p.x)*innerWidth,p.y*innerHeight,3,0,Math.PI*2);hctx.fillStyle="#d9ffff";hctx.fill();}}hctx.shadowBlur=0;}
function updateGestures(hands){if(!hands||hands.length===0){gestureEl.textContent="WAITING FOR HANDS";hintEl.textContent="Show one or both hands to the camera.";lastPinch=null;return;}const hand=hands[0],pinch=distance(hand[4],hand[8]),center=hand[9];targetRotY=(.5-center.x)*2.3;targetRotX=(center.y-.5)*1.1;if(lastPinch!==null){const delta=pinch-lastPinch;if(Math.abs(delta)>.006)currentScale=THREE.MathUtils.clamp(currentScale+delta*2.2,.45,2.6);}lastPinch=pinch;if(hands.length>=2){const spread=distance(hands[0][9],hands[1][9]);exploded=THREE.MathUtils.clamp((spread-.18)*2.3,0,1);gestureEl.textContent=exploded>.45?"EXPLODED VIEW":"TWO-HAND CONTROL";hintEl.textContent=exploded>.45?"Move hands closer to bring the modules together.":"Move both hands apart to separate the model.";}else{exploded=0;gestureEl.textContent=pinch<.075?"PINCH / SCALE CONTROL":"ONE-HAND ROTATION";hintEl.textContent="Move your hand to rotate. Pinch and spread thumb + index finger to resize.";}}
function animate(){requestAnimationFrame(animate);root.rotation.y+=(targetRotY-root.rotation.y)*.08;root.rotation.x+=(targetRotX-root.rotation.x)*.08;root.scale.setScalar(currentScale);for(const p of parts){const target=p.userData.home.clone().add(p.userData.dir.clone().multiplyScalar(exploded*1.35));p.position.lerp(target,.12);}for(const p of importedMeshes){const target=p.userData.home.clone().add(p.userData.dir.clone().multiplyScalar(exploded*.65));p.position.lerp(target,.12);}outline.visible=!importedModel&&exploded<.15;renderer.render(scene,camera3d);}animate();
async function load3DFile(file,selectedFiles=[]){
  if(!file)return;
  const ext=file.name.toLowerCase().split(".").pop();
  if(!["glb","gltf"].includes(ext)){hintEl.textContent="Choose a .GLB or .GLTF 3D model.";return;}
  hintEl.textContent="Loading 3D model and linked assets...";
  const manager=new THREE.LoadingManager();
  const assetUrls=new Map();
  const cleanup=()=>{for(const url of assetUrls.values())URL.revokeObjectURL(url);assetUrls.clear();};
  for(const asset of selectedFiles){
    if(asset===file)continue;
    const key=asset.webkitRelativePath||asset.name;
    assetUrls.set(key,URL.createObjectURL(asset));
    if(!assetUrls.has(asset.name))assetUrls.set(asset.name,assetUrls.get(key));
  }
  manager.setURLModifier(url=>{
    const clean=decodeURIComponent(url.split(/[?#]/)[0]);
    const base=clean.split("/").pop();
    return assetUrls.get(clean)||assetUrls.get(base)||url;
  });
  try{
    const buffer=await file.arrayBuffer();
    const loader=new GLTFLoader(manager);
    loader.parse(buffer,"",gltf=>{
      if(importedModel){root.remove(importedModel);importedMeshes=[];}
      importedModel=new THREE.Group();
      importedModel.add(gltf.scene);
      const bounds=new THREE.Box3().setFromObject(importedModel);
      const size=bounds.getSize(new THREE.Vector3());
      const center=bounds.getCenter(new THREE.Vector3());
      const maxDim=Math.max(size.x,size.y,size.z)||1;
      gltf.scene.position.sub(center);
      importedModel.scale.setScalar(3.1/maxDim);
      root.add(importedModel);
      parts.forEach(p=>p.visible=false);
      outline.visible=false;
      importedModel.traverse(node=>{
        if(node.isMesh){
          node.userData.home=node.position.clone();
          const wp=node.getWorldPosition(new THREE.Vector3());
          node.userData.dir=wp.clone().normalize();
          importedMeshes.push(node);
        }
      });
      objectName.textContent=file.name.length>24?file.name.slice(0,21)+"...":file.name;
      currentScale=1;targetRotX=0;targetRotY=0;exploded=0;
      hintEl.textContent="3D model loaded. Move one hand to rotate, pinch to zoom, and spread both hands to separate mesh parts.";
      gestureEl.textContent="3D MODEL LOADED";
      cleanup();
    },err=>{
      cleanup();
      hintEl.textContent="Could not read this model. For .GLTF, select its .BIN and texture files together. "+(err?.message||"");
    });
  }catch(err){
    cleanup();
    hintEl.textContent="Model load failed: "+err.message;
  }
}
importBtn.addEventListener("click",()=>modelInput.click());modelInput.addEventListener("change",()=>{const files=Array.from(modelInput.files||[]);const model=files.find(f=>/\.glb$/i.test(f.name))||files.find(f=>/\.gltf$/i.test(f.name));load3DFile(model,files);});
async function start(){try{statusEl.textContent="LOADING AI HAND TRACKER";const vision=await FilesetResolver.forVisionTasks("https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/wasm");handLandmarker=await HandLandmarker.createFromOptions(vision,{baseOptions:{modelAssetPath:"https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task",delegate:"GPU"},runningMode:"VIDEO",numHands:2});stream=await navigator.mediaDevices.getUserMedia({video:{facingMode:"user",width:{ideal:1280},height:{ideal:720}},audio:false});video.srcObject=stream;await video.play();statusEl.textContent="SYSTEM ONLINE";dot.style.background="#5dffb0";startBtn.textContent="CAMERA RUNNING";hintEl.textContent="Hand tracking is active. Try pinching, moving and using both hands.";predict();}catch(err){statusEl.textContent="SETUP ERROR";dot.style.background="#ff5b6b";gestureEl.textContent="CAMERA / MODEL ERROR";hintEl.textContent=err.message+" — Open this page using HTTPS and allow camera access.";}}
function predict(){if(video.readyState>=2&&video.currentTime!==lastVideoTime){lastVideoTime=video.currentTime;const result=handLandmarker.detectForVideo(video,performance.now());drawHands(result.landmarks);updateGestures(result.landmarks);}requestAnimationFrame(predict);}
startBtn.addEventListener("click",start);
resetBtn.addEventListener("click",()=>{currentScale=1;exploded=0;targetRotX=0;targetRotY=0;lastPinch=null;gestureEl.textContent="MODEL RESET";hintEl.textContent="The virtual test model has returned to its starting state.";});