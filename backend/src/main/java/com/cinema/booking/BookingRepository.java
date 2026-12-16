package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.cinema.auth.User.Language;
import com.cinema.catalog.SeatType;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface BookingRepository extends JpaRepository<Booking, Long> {

	record TakenSeat(Long seatId, Booking.Status status) {
	}

	record BookingRow(Long id, String email, Long movieId, Long showtimeId, String movieTitle, String hallName, Instant startsAt, Booking.Status status,
			BigDecimal total, Instant holdExpiresAt, Instant ticketUsedAt, Long invoiceNumber,
			Instant paidAt, int durationMinutes, String stripeSessionId, String pickupCode, Instant snacksCollectedAt,
			boolean isEvent, Language language, String promoCode, BigDecimal promoDiscount, BigDecimal giftCardAmount) {
	}

	record SeatRow(Long bookingId, String rowLabel, int number, SeatType type, BigDecimal price) {
	}

	/** snackId is null once the snack was deleted from the menu. */
	record SnackRow(Long bookingId, Long snackId, String name, BigDecimal price, int quantity, int points) {

		BigDecimal total() {
			return price.multiply(BigDecimal.valueOf(quantity));
		}

	}

	/** total is null when nothing was sold. */
	record Sales(BigDecimal total, Long bookings) {
	}

	/** soldSeats and revenue count paid bookings only. */
	record Showing(Long showtimeId, Long movieId, String movieTitle, String hallName, Instant startsAt, Long soldSeats,
			Long capacity, BigDecimal revenue) {
	}

	record SeatSales(Long seatId, String hallName, String rowLabel, int number, SeatType type, double x, Long sold) {
	}

	String SELECT_ROW = """
			select new com.cinema.booking.BookingRepository$BookingRow(
			    b.id, u.email, m.id, st.id, m.title, h.name, st.startsAt, b.status, b.total, b.holdExpiresAt, b.ticketUsedAt,
			    b.invoiceNumber, b.paidAt, m.durationMinutes, b.stripeSessionId, b.pickupCode, b.snacksCollectedAt,
			    m.eventId is not null, u.language, b.promoCode, b.promoDiscount, b.giftCardAmount)
			from Booking b join User u on u.id = b.userId join Showtime st on st.id = b.showtimeId
			join Movie m on m.id = st.movieId join Hall h on h.id = st.hallId
			""";

	String SELECT_SEATS = """
			select new com.cinema.booking.BookingRepository$SeatRow(b.id, s.rowLabel, s.number, s.type, bs.price)
			from Booking b join b.seats bs join Seat s on s.id = bs.seatId
			""";

	String SELECT_SNACKS = """
			select new com.cinema.booking.BookingRepository$SnackRow(b.id, s.snackId, s.name, s.price, s.quantity, s.points)
			from Booking b join b.snacks s
			""";

	@Query(SELECT_ROW + "where b.userId = :userId order by b.id desc")
	List<BookingRow> findRowsByUser(Long userId);

	@Query(SELECT_SEATS + "where b.userId = :userId order by s.rowLabel, s.number")
	List<SeatRow> findSeatsByUser(Long userId);

	@Query(SELECT_SNACKS + "where b.userId = :userId order by s.points, s.name")
	List<SnackRow> findSnacksByUser(Long userId);

	@Query(SELECT_SNACKS + "where b.id = :id order by s.points, s.name")
	List<SnackRow> findSnacks(Long id);

	/**
	 * Loyalty points: one for every whole dinar of each paid booking, minus those spent. A held booking has spent its
	 * points too; they come back by themselves if it is never paid. exceptId is left out, to change its order.
	 */
	@Query(value = """
			SELECT CAST(
			    coalesce((SELECT sum(floor(total)) FROM bookings WHERE user_id = :userId AND status = 'PAID'), 0)
			    - coalesce((SELECT sum(s.points) FROM booking_snacks s JOIN bookings b ON b.id = s.booking_id
			        WHERE b.user_id = :userId AND b.status IN ('HELD', 'PAID') AND b.id <> :exceptId), 0) AS BIGINT)
			""", nativeQuery = true)
	long countPoints(Long userId, Long exceptId);

	@Query("select b.id from Booking b where b.pickupCode = :code")
	Optional<Long> findIdByPickupCode(String code);

	/** Returns 1 for the first time and 0 for any later one, even when two arrive together. */
	@Modifying
	@Query("update Booking b set b.snacksCollectedAt = :now where b.id = :id and b.status = PAID and b.snacksCollectedAt is null")
	int collectSnacks(Long id, Instant now);

	@Query(SELECT_ROW + "order by b.id desc")
	List<BookingRow> findAllRows();

	@Query(SELECT_SEATS + "order by s.rowLabel, s.number")
	List<SeatRow> findAllSeats();

	/** Bookings paid in this period. A payment that was refunded never made its booking PAID, so it isn't counted. */
	@Query("""
			select new com.cinema.booking.BookingRepository$Sales(sum(b.total), count(b)) from Booking b
			where b.status = PAID and b.paidAt >= :from and b.paidAt < :to
			""")
	Sales findSales(Instant from, Instant to);

	@Query("""
			select new com.cinema.booking.BookingRepository$Showing(st.id, m.id, m.title, h.name, st.startsAt,
			    (select count(bs) from Booking b join b.seats bs where b.showtimeId = st.id and b.status = PAID),
			    (select count(s) from Seat s where s.hallId = h.id),
			    (select coalesce(sum(b.total), 0bd) from Booking b where b.showtimeId = st.id and b.status = PAID))
			from Showtime st join Movie m on m.id = st.movieId join Hall h on h.id = st.hallId
			where st.startsAt >= :from and st.startsAt < :to order by st.startsAt, h.name
			""")
	List<Showing> findShowings(Instant from, Instant to);

	/** Every seat with how often it was sold for showings in this period, row by row from the screen. */
	@Query("""
			select new com.cinema.booking.BookingRepository$SeatSales(s.id, h.name, s.rowLabel, s.number, s.type, s.x,
			    (select count(bs) from Booking b join b.seats bs join Showtime st on st.id = b.showtimeId
			     where bs.seatId = s.id and b.status = PAID and st.startsAt >= :from and st.startsAt < :to))
			from Seat s join Hall h on h.id = s.hallId order by s.z, s.x
			""")
	List<SeatSales> findSeatSales(Instant from, Instant to);

	@Query(SELECT_ROW + "where b.id = :id")
	BookingRow findRow(Long id);

	@Query(SELECT_SEATS + "where b.id = :id order by s.rowLabel, s.number")
	List<SeatRow> findSeats(Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Booking b where b.id = :id")
	Optional<Booking> findLockedById(Long id);

	/** Seats this user holds or has paid for. Cancelled and refunded bookings have no seat rows. */
	@Query("select count(s) from Booking b join b.seats s where b.userId = :userId and b.showtimeId = :showtimeId")
	long countSeats(Long userId, Long showtimeId);

	/** Returns 1 for the first scan and 0 for any later one, even when two arrive together. */
	@Modifying
	@Query("update Booking b set b.ticketUsedAt = :now where b.id = :id and b.status = PAID and b.ticketUsedAt is null")
	int useTicket(Long id, Instant now);

	@Query("""
			select new com.cinema.booking.BookingRepository$TakenSeat(s.seatId, b.status)
			from Booking b join b.seats s
			where b.showtimeId = :showtimeId and (b.status <> HELD or b.holdExpiresAt > :now)
			""")
	List<TakenSeat> findTakenSeats(Long showtimeId, Instant now);

	/** Payments wait here for each other until they commit, so invoice numbers have no gaps or duplicates. */
	@Query(value = "SELECT 1 FROM pg_advisory_xact_lock(hashtext('invoice_number'))", nativeQuery = true)
	int lockInvoiceNumbers();

	@Query("select coalesce(max(b.invoiceNumber), 0) + 1 from Booking b")
	long nextInvoiceNumber();

	/**
	 * Cancels expired holds, frees their seats and returns their ids. Locks in id order, so concurrent calls don't
	 * deadlock.
	 */
	@Query(value = """
			WITH expired AS (
			    SELECT id FROM bookings
			    WHERE status = 'HELD' AND hold_expires_at <= :now
			    ORDER BY id FOR UPDATE
			), cancelled AS (
			    UPDATE bookings SET status = 'CANCELLED' WHERE id IN (SELECT id FROM expired)
			), freed AS (
			    DELETE FROM booking_seats WHERE booking_id IN (SELECT id FROM expired)
			)
			SELECT id FROM expired
			""", nativeQuery = true)
	List<Long> releaseExpired(Instant now);

	@Query("select distinct b.showtimeId from Booking b where b.id in :ids")
	List<Long> findShowtimeIds(List<Long> ids);

	@Modifying
	@Query("""
			update Booking b set b.status = CANCELLED
			where b.id = :id and b.showtimeId = :showtimeId and b.userId = :userId and b.status = HELD
			""")
	int cancelHold(Long id, Long showtimeId, Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Booking b where b.userId = :userId and b.status = HELD order by b.id")
	List<Booking> findLockedHolds(Long userId);

	/** Keeps those that ever opened a Stripe page: a late payment needs its booking to be refunded. */
	@Modifying
	@Query("delete from Booking b where b.userId = :userId and b.status = CANCELLED and b.stripeSessionId is null")
	void deleteNeverPaid(Long userId);

	@Modifying
	@Query(value = "DELETE FROM booking_seats WHERE booking_id = :bookingId", nativeQuery = true)
	void freeSeats(Long bookingId);

}
