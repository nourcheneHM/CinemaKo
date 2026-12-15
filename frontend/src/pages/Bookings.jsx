import BookingList from '../components/BookingList.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'

export default function Bookings() {
  return (
    <div className="page">
      <title>My bookings | CinemaKo</title>
      <Breadcrumbs page="My bookings" />
      <h1>My bookings</h1>
      <BookingList />
    </div>
  )
}
