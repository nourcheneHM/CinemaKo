import { motion } from 'motion/react'
import { Link } from 'react-router'

const MotionLink = motion.create(Link)
const spring = { type: 'spring', stiffness: 500, damping: 28 }

/** Every button and button-like link lifts under the pointer and gives way when pressed. */
export function Button({ className = '', ...props }) {
  return (
    <motion.button type="button" className={`button ${className}`} transition={spring}
      whileHover={props.disabled ? undefined : { y: -2 }} whileTap={props.disabled ? undefined : { scale: 0.96 }} {...props} />
  )
}

export function ButtonLink({ className = '', ...props }) {
  return <MotionLink className={`button ${className}`} transition={spring} whileHover={{ y: -2 }} whileTap={{ scale: 0.96 }} {...props} />
}
