import { Canvas, useFrame, useThree } from '@react-three/fiber'
import { t } from 'i18next'
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react'
import * as THREE from 'three'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js'
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js'
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js'
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js'
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js'
import { price } from '../format.js'
import { curve, facing, seatLabel, seatState, TYPE_NAMES } from '../seats.js'
import { backdropUrl } from './Artwork.jsx'

// The database uses metres with the screen at z=0 and seats at z>0, which is also how the scene is laid out.
// seats.js adds the bend of the rows.
const SCREEN_RATIO = 2.39
const EYE_HEIGHT = 1.15
const SEAT_PITCH = 0.6
const TYPE_COLORS = { STANDARD: '#a3121f', VIP: '#6d3aa0', COUPLE: '#c4566b', WHEELCHAIR: '#4d7fb8' }
const STATE_COLORS = { HELD: '#5d5552', BOOKED: '#241b1a' }
const GOLD = new THREE.Color('#ffb62e').multiplyScalar(4) // brighter than white, so the bloom picks it up

export default function Hall3D({ seats, selectedIds, mineLabels, locked, onToggle, movie, viewSeat, onTooSlow }) {
  const [hovered, setHovered] = useState(null)
  const [fine, setFine] = useState(true) // shadows, bloom and sharp pixels; dropped when frames come too slowly
  const hall = useHall(seats)
  const view = { seats, selectedIds, mineLabels, hoveredId: hovered?.id }

  function choose(seat) {
    const state = seatState(seat, selectedIds, mineLabels)
    if (!locked && (state === 'FREE' || state === 'selected')) onToggle(seat)
  }

  return (
    <div className="hall-3d">
      <Canvas frameloop="demand" shadows dpr={fine ? [1, 1.75] : 1} onCreated={drawShadowsOnce} camera={{ fov: 50, near: 0.05, far: 90 }} role="img"
        aria-label={t('3D view of the hall. To choose seats with a keyboard, use the 2D map.')}>
        <color attach="background" args={['#050303']} />
        <Lights hall={hall} fine={fine} />
        <Screen hall={hall} picture={backdropUrl(movie)} />
        <Room hall={hall} />
        {SHAPES.map((shape) => (
          <SeatGroup key={shape.name} shape={shape} view={view} onChoose={choose} onHover={setHovered} />
        ))}
        <CameraRig hall={hall} viewSeat={viewSeat} />
        <SpeedCheck fine={fine} onSlow={() => (fine ? setFine(false) : onTooSlow?.())} />
        {fine && <Bloom />}
      </Canvas>
      <p className="hall-hint" aria-hidden="true">
        {hovered
          ? `${seatLabel(hovered)}, ${t(TYPE_NAMES[hovered.type])}, ${price(hovered.price)}`
          : viewSeat ? t('The view from {{seat}}. Drag to look around.', { seat: seatLabel(viewSeat) }) : t('Drag to turn the hall, click a seat to choose it.')}
      </p>
    </div>
  )
}

/** Only what you see from one seat, small and plain: no shadows, no bloom, nothing to click. */
export function SeatView({ seats, selectedIds, mineLabels, movie, seat }) {
  const hall = useHall(seats)
  const view = { seats, selectedIds, mineLabels }
  return (
    <Canvas frameloop="demand" dpr={[1, 1.5]} camera={{ fov: 62, near: 0.05, far: 90 }}>
      <color attach="background" args={['#050303']} />
      <Lights hall={hall} />
      <Screen hall={hall} picture={backdropUrl(movie)} />
      <Room hall={hall} />
      {SHAPES.map((shape) => <SeatGroup key={shape.name} shape={shape} view={view} />)}
      <SeatCamera hall={hall} seat={seat} />
    </Canvas>
  )
}

/** Moves over to the seat in a moment, so neighbouring seats feel like one hall. */
function SeatCamera({ hall, seat }) {
  const { camera, invalidate } = useThree()
  const started = useRef(false)
  const eyes = useMemo(() => eyesAt(seat), [seat])
  useEffect(() => invalidate(), [eyes, invalidate])
  useFrame((_, delta) => {
    const jump = !started.current || window.matchMedia('(prefers-reduced-motion: reduce)').matches
    started.current = true
    camera.position.lerp(eyes, jump ? 1 : 1 - Math.exp(-Math.min(delta, 0.05) * 14))
    camera.lookAt(0, hall.screenY, 0)
    if (camera.position.distanceTo(eyes) > 0.01) invalidate()
  })
  return null
}

const eyesAt = (seat) => new THREE.Vector3(seat.x, seat.y + EYE_HEIGHT, seat.z - curve(seat.x))

/** Nothing that casts a shadow ever moves. */
function drawShadowsOnce({ gl }) {
  gl.shadowMap.autoUpdate = false
  gl.shadowMap.needsUpdate = true
}

/** The seats are new objects whenever one is taken, but the room around them only changes with the hall. */
function useHall(seats) {
  // oxlint-disable-next-line react/exhaustive-deps
  return useMemo(() => measure(seats), [seats[0].id, seats.length])
}

function measure(seats) {
  const halfWidth = Math.max(...seats.map((seat) => Math.abs(seat.x)))
  const screenWidth = Math.max(halfWidth * 2.05, 5)
  const screenHeight = screenWidth / SCREEN_RATIO
  const rows = [...Map.groupBy(seats, (seat) => seat.rowLabel).values()].map(([seat]) => ({ y: seat.y, z: seat.z }))
  const depth = Math.max(...rows.map((row) => row.z))
  const top = Math.max(...rows.map((row) => row.y))
  return {
    rows, halfWidth, screenWidth, screenHeight, depth, top,
    screenY: 1 + screenHeight / 2,
    rowGap: rows.length > 1 ? rows[1].z - rows[0].z : 1.2,
    wallX: halfWidth + 1.7,
    back: depth + 1.6,
    height: Math.max(top + 3.4, screenHeight + 2),
  }
}

/* Light */

function Lights({ hall, fine }) {
  const target = useMemo(() => {
    const object = new THREE.Object3D()
    object.position.set(0, 0, hall.depth * 0.75)
    return object
  }, [hall.depth])

  return (
    <>
      <hemisphereLight args={['#ffe2c4', '#2a0b0d', 0.55]} />
      <primitive object={target} />
      {/* The screen lights the hall, and the seats throw shadows away from it */}
      <spotLight position={[0, hall.screenY + 1.6, 0.4]} target={target} color="#dfe8ff" intensity={170} angle={1.15} penumbra={0.9} decay={1.7}
        castShadow={fine} shadow-mapSize={[2048, 2048]} shadow-bias={-0.0004} shadow-normalBias={0.03} />
      <spotLight position={[0, hall.height - 0.2, hall.depth * 0.5]} target={target} color="#ffc98a" intensity={60} angle={1.2} penumbra={1} decay={1.6} />
      {[-1, 1].flatMap((side) => [0.3, 0.85].map((part) => (
        <pointLight key={side * part} position={[side * (hall.wallX - 0.6), hall.top * part + 2.1, hall.depth * part]}
          color="#ff9d4a" intensity={9} distance={7} decay={1.8} />
      )))}
    </>
  )
}

/** Only bright things glow: the screen, the wall lights and your own seats. */
function Bloom() {
  const { gl, scene, camera, size, viewport } = useThree()
  const composer = useMemo(() => {
    const target = new THREE.WebGLRenderTarget(1, 1, { type: THREE.HalfFloatType, samples: 4 })
    const made = new EffectComposer(gl, target)
    made.addPass(new RenderPass(scene, camera))
    made.addPass(new UnrealBloomPass(new THREE.Vector2(1, 1), 0.26, 0.6, 1))
    made.addPass(new OutputPass())
    return made
  }, [gl, scene, camera])
  useEffect(() => {
    composer.setPixelRatio(viewport.dpr)
    composer.setSize(size.width, size.height)
  }, [composer, size, viewport.dpr])
  useEffect(() => () => {
    composer.passes.forEach((pass) => pass.dispose())
    composer.dispose()
  }, [composer])
  useFrame(() => composer.render(), 1) // a priority above 0 replaces the normal drawing
  return null
}

/** Times the frames while the camera moves. Too slow once: plainer pictures. Still too slow: back to the 2D map. */
function SpeedCheck({ fine, onSlow }) {
  const frames = useRef([])
  useEffect(() => {
    frames.current = []
  }, [fine])
  useFrame((_, delta) => {
    if (delta > 0.5) return // the pause before a movement, not a slow frame
    frames.current.push(delta)
    if (frames.current.length < 50) return
    // The first frames are spent compiling. The median ignores single hiccups.
    const median = frames.current.slice(15).sort((a, b) => a - b)[17]
    frames.current = []
    if (median > (fine ? 1 / 40 : 1 / 22)) onSlow()
  })
  return null
}

/* The room */

function Screen({ hall, picture }) {
  const [texture, setTexture] = useState(null)
  const invalidate = useThree((state) => state.invalidate)
  useEffect(() => {
    if (!picture) return
    let loaded
    let stopped = false
    // If the picture can't load, the screen simply stays lit
    new THREE.TextureLoader().load(picture, (next) => {
      loaded = next
      if (stopped) return next.dispose()
      next.colorSpace = THREE.SRGBColorSpace
      // Crop the 16:9 picture to the wide screen
      const visible = 16 / 9 / SCREEN_RATIO
      next.repeat.set(1, visible)
      next.offset.set(0, (1 - visible) / 2)
      setTexture(next)
      invalidate()
    })
    return () => {
      stopped = true
      loaded?.dispose()
    }
  }, [picture, invalidate])

  return (
    <group position={[0, hall.screenY, 0]}>
      <mesh position={[0, 0, -0.06]}>
        <planeGeometry args={[hall.screenWidth + 0.35, hall.screenHeight + 0.35]} />
        <meshBasicMaterial color="#000" />
      </mesh>
      <mesh>
        <planeGeometry args={[hall.screenWidth, hall.screenHeight]} />
        <meshBasicMaterial key={texture ? 'picture' : 'blank'} map={texture} color={texture ? [1.25, 1.25, 1.25] : [1.1, 1.05, 0.95]} />
      </mesh>
    </group>
  )
}

function Room({ hall }) {
  const parts = useMemo(() => buildRoom(hall), [hall])
  useEffect(() => () => Object.values(parts).forEach((geometry) => geometry.dispose()), [parts])
  const middle = hall.back / 2
  // Planes are only visible from the front, so from outside you look straight into the hall
  return (
    <>
      <mesh geometry={parts.floor} receiveShadow><meshStandardMaterial color="#4a161c" roughness={0.95} /></mesh>
      <mesh geometry={parts.edges}><meshBasicMaterial color={[1.1, 0.62, 0.24]} /></mesh>
      <mesh geometry={parts.curtains} receiveShadow><meshStandardMaterial color="#a01322" emissive="#3a0509" roughness={0.75} side={THREE.DoubleSide} /></mesh>
      <mesh geometry={parts.panels} receiveShadow><meshStandardMaterial color="#1d1112" roughness={0.85} /></mesh>
      <mesh geometry={parts.sconces}><meshBasicMaterial color={[2.6, 1.5, 0.65]} /></mesh>
      <WallGlow hall={hall} />
      {[-1, 1].map((side) => (
        <mesh key={side} position={[side * hall.wallX, hall.height / 2, middle]} rotation={[0, -side * Math.PI / 2, 0]}>
          <planeGeometry args={[hall.back + 2, hall.height]} />
          <meshStandardMaterial color="#1a0c0e" roughness={0.9} />
        </mesh>
      ))}
      <mesh position={[0, hall.height / 2, -0.5]}>
        <planeGeometry args={[hall.wallX * 2, hall.height]} />
        <meshStandardMaterial color="#0b0606" />
      </mesh>
      <mesh position={[0, hall.height / 2, hall.back]} rotation={[0, Math.PI, 0]}>
        <planeGeometry args={[hall.wallX * 2, hall.height]} />
        <meshStandardMaterial color="#1a0c0e" />
      </mesh>
      <mesh position={[0, hall.height, middle]} rotation={[Math.PI / 2, 0, 0]}>
        <planeGeometry args={[hall.wallX * 2, hall.back + 2]} />
        <meshStandardMaterial color="#0d0708" />
      </mesh>
    </>
  )
}

const SCONCE_STEP = 2.4
const sconcePlaces = (hall) => Array.from({ length: Math.floor(hall.back / SCONCE_STEP) }, (_, i) => {
  const z = 1.6 + i * SCONCE_STEP
  return { z, y: floorAt(hall, z) + 2 }
})
const floorAt = (hall, z) => hall.rows.findLast((row) => row.z - hall.rowGap / 2 <= z)?.y ?? 0

/** Everything that stands still, merged so that each material is drawn once. */
function buildRoom(hall) {
  const floor = [new THREE.BoxGeometry(hall.wallX * 2, 0.1, hall.back + 1).toNonIndexed().translate(0, -0.05, hall.back / 2)]
  const edges = []
  for (const row of hall.rows) {
    const front = row.z - hall.rowGap / 2
    if (row.y > 0) {
      floor.push(step(hall, front, hall.back + 1.5, 0, row.y))
      // A line of light along the edge of each step
      edges.push(step(hall, front - 0.02, front + 0.02, row.y - 0.03, 0.036))
    }
  }

  const curtains = []
  const curtainWidth = hall.wallX - hall.screenWidth / 2 + 0.25
  for (const side of [-1, 1]) {
    const cloth = new THREE.PlaneGeometry(curtainWidth, hall.height, 60, 1)
    const position = cloth.attributes.position
    for (let i = 0; i < position.count; i++) position.setZ(i, Math.sin(position.getX(i) * 17) * 0.11)
    cloth.computeVertexNormals()
    curtains.push(cloth.translate(side * (hall.wallX - curtainWidth / 2), hall.height / 2, 0.2))
  }

  const panels = []
  const sconces = []
  for (const side of [-1, 1]) {
    for (const { y, z } of sconcePlaces(hall)) {
      // Wall panels between the lights. One-sided like the walls, so they don't hide the hall from outside
      panels.push(new THREE.PlaneGeometry(1.9, hall.height - 0.6).rotateY(-side * Math.PI / 2).translate(side * (hall.wallX - 0.11), hall.height / 2, z + SCONCE_STEP / 2))
      sconces.push(new THREE.CylinderGeometry(0.07, 0.045, 0.34, 12).toNonIndexed().translate(side * (hall.wallX - 0.1), y, z))
    }
  }
  return {
    floor: mergeGeometries(floor), edges: mergeGeometries(edges), curtains: mergeGeometries(curtains),
    panels: mergeGeometries(panels), sconces: mergeGeometries(sconces),
  }
}

/** A slab across the hall that bends like the rows, from one distance to another. */
function step(hall, front, back, y, height) {
  const shape = new THREE.Shape()
  const points = 24
  for (let i = 0; i <= points; i++) {
    const x = (i / points * 2 - 1) * hall.wallX
    shape[i ? 'lineTo' : 'moveTo'](x, front - curve(x))
  }
  for (let i = points; i >= 0; i--) {
    const x = (i / points * 2 - 1) * hall.wallX
    shape.lineTo(x, back - curve(x))
  }
  return new THREE.ExtrudeGeometry(shape, { depth: height, bevelEnabled: false }).rotateX(Math.PI / 2).translate(0, y + height, 0)
}

/** The pool of light each sconce leaves on the wall: cheaper than a real light for every one of them. */
function WallGlow({ hall }) {
  const texture = useMemo(() => {
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 64
    const context = canvas.getContext('2d')
    const gradient = context.createRadialGradient(32, 32, 0, 32, 32, 32)
    gradient.addColorStop(0, 'rgba(255,165,90,0.42)')
    gradient.addColorStop(0.35, 'rgba(255,145,70,0.16)')
    gradient.addColorStop(0.7, 'rgba(255,130,60,0.035)')
    gradient.addColorStop(1, 'rgba(255,120,50,0)')
    context.fillStyle = gradient
    context.fillRect(0, 0, 64, 64)
    return new THREE.CanvasTexture(canvas)
  }, [])
  useEffect(() => () => texture.dispose(), [texture])
  return [-1, 1].flatMap((side) => sconcePlaces(hall).map(({ y, z }) => (
    <mesh key={`${side} ${z}`} position={[side * (hall.wallX - 0.13), y, z]} rotation={[0, -side * Math.PI / 2, 0]}>
      <planeGeometry args={[3, 4.4]} />
      <meshBasicMaterial map={texture} transparent blending={THREE.AdditiveBlending} depthWrite={false} />
    </mesh>
  )))
}

/* Seats: one drawing call per shape and material, however many seats there are */

const block = (width, height, depth, radius, segments = 2) => new RoundedBoxGeometry(width, height, depth, segments, radius)

/** arms: which sides have an armrest. Couple seats share the middle, so they are one sofa. */
function armchair({ width = 0.5, shift = 0, arms = [-1, 1], tall = false }) {
  const fabric = [
    block(width, 0.17, 0.52, 0.06).translate(shift, 0.43, -0.02),
    block(width, 0.66, 0.13, 0.055).rotateX(0.2).translate(shift, 0.79, 0.29),
    block(width - 0.1, tall ? 0.26 : 0.16, 0.1, 0.045).rotateX(0.2).translate(shift, tall ? 1.18 : 1.08, 0.335),
  ]
  const frame = [block(width - 0.1, 0.32, 0.4, 0.03, 1).translate(shift, 0.18, 0.03)]
  for (const side of arms) {
    fabric.push(block(0.085, 0.06, 0.44, 0.025).translate(side * SEAT_PITCH / 2, 0.64, 0))
    frame.push(block(0.05, 0.6, 0.34, 0.02, 1).translate(side * SEAT_PITCH / 2, 0.32, 0.04))
  }
  return { fabric: mergeGeometries(fabric), frame: mergeGeometries(frame) }
}

// Made once and shared, for as long as the page is open
const SHAPES = [
  { name: 'standard', fits: (seat) => seat.type === 'STANDARD' || (seat.type === 'COUPLE' && !seat.pairId), ...armchair({}) },
  { name: 'vip', fits: (seat) => seat.type === 'VIP', ...armchair({ width: 0.52, tall: true }) },
  { name: 'couple-left', fits: (seat) => seat.pairId && seat.number % 2 === 1, ...armchair({ width: 0.57, shift: 0.02, arms: [-1] }) },
  { name: 'couple-right', fits: (seat) => seat.pairId && seat.number % 2 === 0, ...armchair({ width: 0.57, shift: -0.02, arms: [1] }) },
  {
    name: 'wheelchair', fits: (seat) => seat.type === 'WHEELCHAIR',
    fabric: block(0.5, 0.03, 0.9, 0.015, 1).translate(0, 0.02, 0),
    frame: block(0.56, 0.02, 0.96, 0.01, 1).translate(0, 0.01, 0),
  },
]

function SeatGroup({ shape, view, onChoose, onHover }) {
  const fabric = useRef(null)
  const frame = useRef(null)
  const invalidate = useThree((state) => state.invalidate)
  const seats = view.seats.filter(shape.fits)
  const places = seats.map((seat) => seat.id).join()

  useLayoutEffect(() => {
    const object = new THREE.Object3D()
    seats.forEach((seat, i) => {
      object.position.set(seat.x, seat.y, seat.z - curve(seat.x))
      object.rotation.y = facing(seat.x)
      object.updateMatrix()
      fabric.current?.setMatrixAt(i, object.matrix)
      frame.current?.setMatrixAt(i, object.matrix)
    })
    for (const { current } of [fabric, frame]) {
      if (!current) continue
      current.instanceMatrix.needsUpdate = true
      current.computeBoundingSphere()
    }
    // The seats are new objects on every poll, but their places only change with the showtime
    // oxlint-disable-next-line react/exhaustive-deps
  }, [places])

  useLayoutEffect(() => {
    if (!fabric.current) return
    const color = new THREE.Color()
    seats.forEach((seat, i) => {
      const state = seatState(seat, view.selectedIds, view.mineLabels)
      if (state === 'selected' || state === 'mine') color.copy(GOLD)
      else color.set(STATE_COLORS[state] ?? TYPE_COLORS[seat.type])
      if (state === 'FREE' && seat.id === view.hoveredId) color.multiplyScalar(2.2)
      fabric.current.setColorAt(i, color)
    })
    fabric.current.instanceColor.needsUpdate = true
    invalidate()
  })

  if (!seats.length) return null
  return (
    <group
      onClick={(event) => {
        event.stopPropagation()
        if (event.delta < 6) onChoose(seats[event.instanceId]) // more than that was a drag
      }}
      onPointerMove={(event) => {
        event.stopPropagation()
        onHover(seats[event.instanceId])
      }}
      onPointerOut={() => onHover(null)}
    >
      <instancedMesh ref={fabric} args={[shape.fabric, undefined, seats.length]} dispose={null} castShadow receiveShadow>
        <meshStandardMaterial roughness={0.7} />
      </instancedMesh>
      <instancedMesh ref={frame} args={[shape.frame, undefined, seats.length]} dispose={null} castShadow receiveShadow>
        <meshStandardMaterial color="#171011" roughness={0.5} metalness={0.3} />
      </instancedMesh>
    </group>
  )
}

/* Camera */

/** Flies between the hall overview and a seat. Dragging turns the hall, or your head when seated. */
function CameraRig({ hall, viewSeat }) {
  const { camera, gl, size, invalidate } = useThree()
  const controls = useRef(null)
  const move = useRef(null)
  const started = useRef(false)
  const aspect = size.width / size.height

  useEffect(() => {
    const orbit = new OrbitControls(camera, gl.domElement)
    orbit.enablePan = false
    orbit.addEventListener('change', () => invalidate())
    controls.current = orbit
    return () => {
      orbit.dispose()
      started.current = false
    }
  }, [camera, gl, invalidate])

  const seatId = viewSeat?.id
  useEffect(() => {
    const screen = new THREE.Vector3(0, hall.screenY, 0)
    const middle = new THREE.Vector3(0, hall.top * 0.4, hall.depth * 0.5)
    const back = Math.max(1, 1.05 / aspect) // further away on narrow screens
    const to = viewSeat
      ? eyesAt(viewSeat)
      : middle.clone().add(new THREE.Vector3(hall.halfWidth * 0.55, hall.top + hall.depth * 0.42, hall.depth * 0.95).multiplyScalar(back))
    const calm = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    if (!started.current) {
      // The first view glides in from higher up
      camera.position.copy(to).add(new THREE.Vector3(2, 3, 5))
      camera.lookAt(middle)
    }
    const ahead = camera.getWorldDirection(new THREE.Vector3()).multiplyScalar(8).add(camera.position)
    started.current = true
    controls.current.enabled = false
    const distance = camera.position.distanceTo(to)
    move.current = {
      progress: calm ? 1 : 0, seconds: Math.min(2.2, 1 + distance / 12),
      from: camera.position.clone(), fromLook: ahead, fromFov: camera.fov,
      to, toLook: viewSeat ? screen : middle, toFov: viewSeat ? 62 : 50,
      // Up and over the rows between two seats
      lift: viewSeat && distance < hall.depth ? Math.min(1.5, distance * 0.25) : 0,
      seated: Boolean(viewSeat),
    }
    invalidate()
    // The seat object is new on every poll; only a different seat should move the camera
    // oxlint-disable-next-line react/exhaustive-deps
  }, [seatId, hall.depth, aspect, camera, invalidate])

  useFrame(({ camera }, delta) => {
    const current = move.current
    if (!current) return
    current.progress = Math.min(1, current.progress + Math.min(delta, 0.05) / current.seconds)
    const eased = THREE.MathUtils.smootherstep(current.progress, 0, 1)
    camera.position.lerpVectors(current.from, current.to, eased)
    camera.position.y += Math.sin(eased * Math.PI) * current.lift
    camera.lookAt(new THREE.Vector3().lerpVectors(current.fromLook, current.toLook, eased))
    camera.fov = THREE.MathUtils.lerp(current.fromFov, current.toFov, eased)
    camera.updateProjectionMatrix()
    if (current.progress < 1) return invalidate()

    move.current = null
    const orbit = controls.current
    const seated = current.seated
    // Seated, the camera orbits a point just in front of the eyes, which feels like turning your head
    orbit.target.copy(seated ? camera.position.clone().lerp(current.toLook, 0.02) : current.toLook)
    orbit.enableZoom = !seated
    orbit.rotateSpeed = seated ? -0.3 : 0.7
    orbit.minDistance = seated ? 0 : 4
    orbit.maxDistance = seated ? Infinity : 45
    orbit.maxPolarAngle = seated ? Math.PI : Math.PI / 2 - 0.05
    orbit.enabled = true
    orbit.update()
  })

  return null
}
