import { useEffect, useMemo, useRef, useState } from 'react'
import { Canvas, useFrame, useThree } from '@react-three/fiber'
import { SRGBColorSpace, TextureLoader, Vector3 } from 'three'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { price, stillUrl } from '../format.js'
import { seatLabel, seatState, TYPE_NAMES } from '../seats.js'

// The database uses metres with the screen at z=0 and seats at z>0, which is also how the scene is laid out
const SCREEN_RATIO = 2.39
const EYE_HEIGHT = 1.15
const TYPE_COLORS = { STANDARD: '#3fa3a6', VIP: '#d8637a', COUPLE: '#a58be0', WHEELCHAIR: '#6fa8ee' }
const STATE_COLORS = { selected: '#ffbe78', mine: '#ffbe78', HELD: '#8b9a9b', BOOKED: '#34565b' }

export default function Hall3D({ seats, selectedIds, mineLabels, locked, onToggle, movie, viewSeat }) {
  const [hovered, setHovered] = useState(null)
  const hall = useMemo(() => measure(seats), [seats])

  return (
    <div className="hall-3d">
      <Canvas frameloop="demand" dpr={[1, 2]} camera={{ fov: 50, near: 0.05, far: 100 }} role="img"
        aria-label="3D view of the hall. To choose seats with a keyboard, use the 2D map.">
        <color attach="background" args={['#031a1f']} />
        <ambientLight intensity={0.9} />
        <pointLight position={[0, hall.screenY, 2]} color="#ffe2bd" intensity={60} decay={1.6} />
        <directionalLight position={[2, 10, hall.depth + 4]} intensity={0.7} />
        <Screen hall={hall} still={stillUrl(movie)} />
        <Floor hall={hall} />
        {seats.map((seat) => {
          const state = seatState(seat, selectedIds, mineLabels)
          return (
            <Seat key={seat.id} seat={seat} state={state} onHover={setHovered}
              onSelect={() => !locked && (state === 'FREE' || state === 'selected') && onToggle(seat)} />
          )
        })}
        <CameraRig hall={hall} viewSeat={viewSeat} />
      </Canvas>
      <p className="hall-hint" aria-hidden="true">
        {hovered
          ? `${seatLabel(hovered)}, ${TYPE_NAMES[hovered.type]}, ${price(hovered.price)}`
          : viewSeat ? `The view from ${seatLabel(viewSeat)}. Drag to look around.` : 'Drag to turn the hall, click a seat to choose it.'}
      </p>
    </div>
  )
}

function measure(seats) {
  const halfWidth = Math.max(...seats.map((seat) => Math.abs(seat.x)))
  const screenWidth = Math.max(halfWidth * 2.1, 5)
  const screenHeight = screenWidth / SCREEN_RATIO
  const rows = [...Map.groupBy(seats, (seat) => seat.rowLabel).values()].map(([seat]) => ({ y: seat.y, z: seat.z }))
  return {
    rows,
    halfWidth,
    screenWidth,
    screenHeight,
    screenY: 1 + screenHeight / 2,
    depth: Math.max(...rows.map((row) => row.z)),
    top: Math.max(...rows.map((row) => row.y)),
    rowGap: rows.length > 1 ? rows[1].z - rows[0].z : 1.2,
  }
}

function Screen({ hall, still }) {
  const [texture, setTexture] = useState(null)
  useEffect(() => {
    if (!still) return
    let loaded
    let stopped = false
    // If the picture can't load, the screen simply stays lit
    new TextureLoader().load(still, (next) => {
      loaded = next
      if (stopped) return next.dispose()
      next.colorSpace = SRGBColorSpace
      // Crop the 16:9 still to the wide screen
      const visible = 16 / 9 / SCREEN_RATIO
      next.repeat.set(1, visible)
      next.offset.set(0, (1 - visible) / 2)
      setTexture(next)
    })
    return () => {
      stopped = true
      loaded?.dispose()
    }
  }, [still])

  return (
    <mesh position={[0, hall.screenY, 0]}>
      <planeGeometry args={[hall.screenWidth, hall.screenHeight]} />
      <meshBasicMaterial key={texture ? 'still' : 'blank'} map={texture} color={texture ? 'white' : '#e9e2d4'} toneMapped={false} />
    </mesh>
  )
}

function Floor({ hall }) {
  const width = hall.halfWidth * 2 + 2.4
  return (
    <>
      <mesh position={[0, -0.05, hall.depth / 2]}>
        <boxGeometry args={[width, 0.1, hall.depth + 3]} />
        <meshStandardMaterial color="#0a2f36" />
      </mesh>
      {hall.rows.filter((row) => row.y > 0).map((row) => (
        <mesh key={row.z} position={[0, row.y / 2, row.z]}>
          <boxGeometry args={[width, row.y, hall.rowGap]} />
          <meshStandardMaterial color="#0d3b43" />
        </mesh>
      ))}
    </>
  )
}

function Seat({ seat, state, onSelect, onHover }) {
  const color = STATE_COLORS[state] ?? TYPE_COLORS[seat.type]
  const lit = state === 'selected' || state === 'mine'
  // The two halves of a couple seat touch each other, but not the next pair
  const width = seat.pairId ? 0.56 : 0.5
  const shift = seat.pairId ? (seat.number % 2 ? 0.02 : -0.02) : 0
  const material = <meshStandardMaterial color={color} emissive={color} emissiveIntensity={lit ? 0.35 : 0.12} />

  return (
    <group
      position={[seat.x + shift, seat.y, seat.z]}
      onClick={(event) => {
        event.stopPropagation()
        if (event.delta < 6) onSelect() // more than that was a drag
      }}
      onPointerOver={(event) => {
        event.stopPropagation()
        onHover(seat)
      }}
      onPointerOut={() => onHover(null)}
    >
      {seat.type === 'WHEELCHAIR' ? (
        <mesh position={[0, 0.04, 0]}>
          <boxGeometry args={[0.5, 0.08, 0.8]} />
          {material}
        </mesh>
      ) : (
        <>
          <mesh position={[0, 0.25, 0]}>
            <boxGeometry args={[width, 0.4, 0.5]} />
            {material}
          </mesh>
          <mesh position={[0, 0.6, 0.27]} rotation={[0.15, 0, 0]}>
            <boxGeometry args={[width, 0.7, 0.12]} />
            {material}
          </mesh>
        </>
      )}
    </group>
  )
}

/** Moves the camera between the hall overview and a seat. Dragging turns the hall, or your head when seated. */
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
    const screen = new Vector3(0, hall.screenY, 0)
    const middle = new Vector3(0, 0.5, hall.depth * 0.45)
    const back = Math.max(1, 1.35 / aspect) // further away on narrow screens
    const to = viewSeat
      ? new Vector3(viewSeat.x, viewSeat.y + EYE_HEIGHT, viewSeat.z)
      : middle.clone().add(new Vector3(hall.halfWidth * 0.7, hall.top + hall.depth * 0.55, hall.depth * 0.95).multiplyScalar(back))
    const ahead = camera.getWorldDirection(new Vector3()).multiplyScalar(6).add(camera.position)
    const jump = !started.current || window.matchMedia('(prefers-reduced-motion: reduce)').matches
    started.current = true
    controls.current.enabled = false
    move.current = { progress: jump ? 1 : 0, from: camera.position.clone(), fromLook: ahead, to, toLook: viewSeat ? screen : middle, seated: Boolean(viewSeat) }
    invalidate()
    // The seat object is new on every poll; only a different seat should move the camera
    // oxlint-disable-next-line react/exhaustive-deps
  }, [seatId, hall.depth, aspect, camera, invalidate])

  useFrame((_, delta) => {
    const current = move.current
    if (!current) return
    current.progress = Math.min(1, current.progress + Math.min(delta, 0.05) / 1.4)
    const eased = 1 - (1 - current.progress) ** 3
    camera.position.lerpVectors(current.from, current.to, eased)
    camera.lookAt(new Vector3().lerpVectors(current.fromLook, current.toLook, eased))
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
