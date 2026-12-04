import * as THREE from 'three';
import RAPIER from '@dimforge/rapier3d-simd-compat';

const params = new URLSearchParams(location.search);
window.__probe = { stage: 'boot' };

async function boot() {
  if (params.has('emu')) {
    const { XRDevice, metaQuest3 } = await import('iwer');
    const dev = new XRDevice(metaQuest3, { stereoEnabled: true });
    dev.installRuntime({ forceInstall: true });
    window.__xrDevice = dev;
  }
  await RAPIER.init();
  const world = new RAPIER.World({ x: 0, y: -9.81, z: 0 });
  world.createCollider(RAPIER.ColliderDesc.cuboid(20, 0.1, 20).setTranslation(0, -0.1, 0));
  const rb = world.createRigidBody(RAPIER.RigidBodyDesc.dynamic().setTranslation(0, 3, -3));
  world.createCollider(RAPIER.ColliderDesc.cuboid(0.5, 0.5, 0.5), rb);

  const renderer = new THREE.WebGLRenderer({ antialias: true });
  renderer.setSize(innerWidth, innerHeight);
  renderer.xr.enabled = true;
  document.body.appendChild(renderer.domElement);
  const gl = renderer.getContext();
  const scene = new THREE.Scene();
  scene.background = new THREE.Color(0x88bbee);
  const camera = new THREE.PerspectiveCamera(70, innerWidth / innerHeight, 0.05, 500);
  camera.position.set(0, 1.6, 2);
  scene.add(new THREE.HemisphereLight(0xffffff, 0x446633, 1.2));
  const sun = new THREE.DirectionalLight(0xffffff, 2); sun.position.set(3, 6, 2); scene.add(sun);
  const ground = new THREE.Mesh(new THREE.PlaneGeometry(40, 40), new THREE.MeshLambertMaterial({ color: 0x55aa44 }));
  ground.rotation.x = -Math.PI / 2; scene.add(ground);
  const box = new THREE.Mesh(new THREE.BoxGeometry(1, 1, 1), new THREE.MeshLambertMaterial({ color: 0xcc4433 }));
  scene.add(box);
  const hands = [0, 1].map((i) => {
    const g = renderer.xr.getControllerGrip(i);
    g.add(new THREE.Mesh(new THREE.SphereGeometry(0.05), new THREE.MeshLambertMaterial({ color: 0x3366ff })));
    scene.add(g); return g;
  });
  let frames = 0;
  renderer.setAnimationLoop(() => {
    world.step();
    const t = rb.translation(); const r = rb.rotation();
    box.position.set(t.x, t.y, t.z); box.quaternion.set(r.x, r.y, r.z, r.w);
    renderer.render(scene, camera);
    frames++;
    window.__probe = { stage: 'running', frames, boxY: t.y, presenting: renderer.xr.isPresenting, rapier: RAPIER.version(), webgl2: gl instanceof WebGL2RenderingContext, renderer: gl.getParameter(gl.RENDERER) };
  });
  if (params.has('emu')) {
    const session = await navigator.xr.requestSession('immersive-vr', { optionalFeatures: ['local-floor'] });
    await renderer.xr.setSession(session);
  }
}
boot().catch((e) => { window.__probe = { stage: 'error', error: String(e && e.stack || e) }; });
