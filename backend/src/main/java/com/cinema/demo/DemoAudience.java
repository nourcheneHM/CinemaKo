package com.cinema.demo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.cinema.catalog.SeatType;
import com.cinema.mail.Formats;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Thirty customers with their bookings and reviews, so that the sales figures, seat maps and film pages aren't empty.
 * Everything random starts from an id, so the same showing always gets the same audience.
 */
class DemoAudience {

	static final String DOMAIN = "@public.local";
	static final int PAST_DAYS = 60;

	static final List<String> NAMES = List.of("Amira Trabelsi", "Youssef Ben Amor", "Salma Jaziri", "Mehdi Chaouachi", "Ines Gharbi",
			"Karim Mansouri", "Nour Hammami", "Walid Bouazizi", "Rania Khelifi", "Aymen Saidi", "Yasmine Ayari", "Omar Dridi", "Hela Mejri",
			"Bilel Riahi", "Farah Ben Youssef", "Anis Jebali", "Mariem Sassi", "Hatem Zouari", "Dorra Chebbi", "Seif Tlili", "Emna Kallel",
			"Ramzi Louati", "Chaima Ferjani", "Nizar Ghannouchi", "Olfa Maalej", "Camille Laurent", "Hugo Moreau", "Emma Wilson",
			"Luca Romano", "Sofia Marin");

	private static final String CUSTOMERS = "(SELECT id FROM users WHERE email LIKE '%" + DOMAIN + "')";

	private record Seat(long id, String rowLabel, int number, SeatType type, Long pairId) {
	}

	private record Showing(long id, long movieId, long hallId, Instant startsAt, BigDecimal basePrice) {
	}

	private record Snack(long id, String name, BigDecimal price) {
	}

	private record Review(int stars, String text, boolean hidden) {

		Review(int stars, String text) {
			this(stars, text, false);
		}

	}

	private final JdbcClient db;
	private final JdbcTemplate batch;

	DemoAudience(JdbcTemplate batch) {
		this.batch = batch;
		this.db = JdbcClient.create(batch);
	}

	/** Always the same numbers for the same id. The factor is there because Random starts alike for seeds close together. */
	static Random random(long id) {
		return new Random(id * 0x9E3779B97F4A7C15L);
	}

	/** Six characters, different for every booking id: an odd factor never maps two of them to the same number. */
	private static String pickupCode(long booking) {
		long number = booking * 805_306_457L;
		return IntStream.range(0, 6).mapToObj(i -> "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".charAt((int) (number >> 5 * i & 31)))
			.map(String::valueOf).collect(Collectors.joining());
	}

	static String emailOf(String name) {
		return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replace(' ', '.') + DOMAIN;
	}

	void addCustomers(String passwordHash) {
		for (int i = 0; i < NAMES.size(); i++) {
			db.sql("""
					INSERT INTO users (email, password_hash, role, name, email_verified, language, created_at)
					VALUES (?, ?, 'CUSTOMER', ?, TRUE, ?, now() - ? * INTERVAL '1 day') ON CONFLICT DO NOTHING
					""").params(emailOf(NAMES.get(i)), passwordHash, NAMES.get(i), i < 25 ? "fr" : "en", PAST_DAYS + 5 + i * 3).update();
		}
	}

	/** Gives every showing since PAST_DAYS that has no audience yet some: full evenings, quiet mornings, and less the further away it is. */
	void fillShowings(LocalDate today) {
		var customers = db.sql("SELECT id FROM users WHERE id IN " + CUSTOMERS + " ORDER BY id").query(Long.class).list();
		for (var showing : showingsWithoutAudience(today.minusDays(PAST_DAYS).atStartOfDay(Formats.ZONE).toInstant())) {
			var random = random(showing.id());
			var free = freeSeats(showing);
			int wanted = (int) Math.max(1, free.size() * crowd(showing, random));
			var groups = new ArrayList<List<Seat>>();
			for (int sold = 0; sold < wanted && groups.size() < customers.size();) {
				var group = pickSeats(free, 1 + random.nextInt(2) + random.nextInt(2) + random.nextInt(3), random);
				if (group.isEmpty()) {
					break;
				}
				free.removeAll(group);
				groups.add(group);
				sold += group.size();
			}
			save(showing, groups, customers, random);
		}
	}

	/** Sells every seat of the showing but the last ones, which are at the front. */
	void sellOut(long showtime, int leave) {
		var showing = db.sql("SELECT id, movie_id, hall_id, starts_at, base_price FROM showtimes WHERE id = ?").param(showtime).query(Showing.class).single();
		var customers = db.sql("SELECT id FROM users WHERE id IN " + CUSTOMERS + " AND id NOT IN (SELECT user_id FROM bookings WHERE showtime_id = ?) ORDER BY id")
			.param(showtime).query(Long.class).list();
		var random = random(showtime);
		var free = freeSeats(showing);
		free.sort(Comparator.comparing(Seat::rowLabel).reversed().thenComparing(Seat::number));
		var groups = new ArrayList<List<Seat>>();
		while (free.size() > leave) {
			// Couple seats first, then rows of 8: both stay whole with 2 and 4
			var group = List.copyOf(free.subList(0, Math.min(free.size() - leave, free.getFirst().pairId() != null ? 2 : 4)));
			free.removeAll(group);
			groups.add(group);
		}
		save(showing, groups, customers, random);
	}

	private List<Showing> showingsWithoutAudience(Instant from) {
		return db.sql("""
				SELECT id, movie_id, hall_id, starts_at, base_price FROM showtimes st
				WHERE starts_at >= ? AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.showtime_id = st.id AND b.user_id IN %s) ORDER BY starts_at, id
				""".formatted(CUSTOMERS)).param(from.atOffset(ZoneOffset.UTC)).query(Showing.class).list();
	}

	private ArrayList<Seat> freeSeats(Showing showing) {
		return new ArrayList<>(db.sql("""
				SELECT id, row_label, number, type, pair_id FROM seats s WHERE hall_id = ?
				AND NOT EXISTS (SELECT 1 FROM booking_seats bs WHERE bs.showtime_id = ? AND bs.seat_id = s.id) ORDER BY row_label, number
				""").params(showing.hallId(), showing.id()).query(Seat.class).list());
	}

	/** The part of the hall that is sold. */
	private static double crowd(Showing showing, Random random) {
		var start = showing.startsAt().atZone(Formats.ZONE);
		double film = 0.6 + random(showing.movieId()).nextDouble() * 0.8;
		double hour = start.getHour() < 13 ? 0.15 : start.getHour() < 16 ? 0.3 : start.getHour() < 19 ? 0.45 : start.getHour() < 22 ? 0.7 : 0.35;
		double day = start.getDayOfWeek().getValue() >= DayOfWeek.FRIDAY.getValue() ? 1.25 : 0.8;
		long ahead = Duration.between(Instant.now(), showing.startsAt()).toDays();
		double soFar = showing.startsAt().isBefore(Instant.now()) ? 1 : ahead < 1 ? 0.8 : ahead < 3 ? 0.5 : ahead < 8 ? 0.25 : 0.07;
		return Math.min(0.85, film * hour * day * soFar * (0.7 + random.nextDouble() * 0.6));
	}

	/** Neighbours close to the middle, a little towards the back. Two people sometimes take a couple seat. Empty if nothing fits. */
	private static List<Seat> pickSeats(List<Seat> free, int count, Random random) {
		if (count == 2 && random.nextInt(4) == 0) {
			var pair = free.stream().filter(seat -> seat.pairId() != null).limit(2).toList();
			if (pair.size() == 2) {
				return pair;
			}
		}
		double middle = free.stream().mapToInt(Seat::number).max().orElse(1) / 2.0 + 0.5;
		double best = Double.MAX_VALUE;
		List<Seat> picked = List.of();
		for (int i = 0; i + count <= free.size(); i++) {
			var group = free.subList(i, i + count);
			var first = group.getFirst();
			if (!first.rowLabel().equals(group.getLast().rowLabel()) || group.getLast().number() - first.number() != count - 1
					|| group.stream().anyMatch(seat -> seat.pairId() != null || seat.type() == SeatType.WHEELCHAIR)) {
				continue;
			}
			double aside = Math.abs((first.number() + group.getLast().number()) / 2.0 - middle);
			double distance = aside + Math.abs(first.rowLabel().charAt(0) - 'A' - middle * 0.8) * 1.2 + random.nextDouble() * 5;
			if (distance < best) {
				best = distance;
				picked = List.copyOf(group);
			}
		}
		return picked;
	}

	/** One paid booking per group, each for another customer. */
	private void save(Showing showing, List<List<Seat>> groups, List<Long> customers, Random random) {
		var people = new ArrayList<>(customers);
		Collections.shuffle(people, random);
		var snacks = db.sql("SELECT id, name, price FROM snacks WHERE available ORDER BY id").query(Snack.class).list();
		Long promo = db.sql("SELECT id FROM promo_codes WHERE code = 'CINEMAKO10' AND percent = 10").query(Long.class).optional().orElse(null);
		var now = Instant.now();
		// The same lock as BookingRepository.lockInvoiceNumbers, so that numbers stay without gaps
		db.sql("SELECT 1 FROM pg_advisory_xact_lock(hashtext('invoice_number'))").query(Integer.class).single();
		long invoice = db.sql("SELECT coalesce(max(invoice_number), 0) FROM bookings").query(Long.class).single();
		var ids = db.sql("SELECT nextval(pg_get_serial_sequence('bookings', 'id')) FROM generate_series(1, ?)").param(groups.size()).query(Long.class).list();
		var bookings = new ArrayList<Object[]>();
		var seats = new ArrayList<Object[]>();
		var orders = new ArrayList<Object[]>();
		for (int i = 0; i < groups.size(); i++) {
			long id = ids.get(i);
			var total = BigDecimal.ZERO;
			for (var seat : groups.get(i)) {
				var price = seat.type().price(showing.basePrice());
				total = total.add(price);
				seats.add(new Object[] { id, showing.id(), seat.id(), price });
			}
			boolean hungry = !snacks.isEmpty() && random.nextInt(100) < 40;
			if (hungry) {
				var snack = snacks.get(random.nextInt(snacks.size()));
				int quantity = 1 + random.nextInt(2);
				total = total.add(snack.price().multiply(BigDecimal.valueOf(quantity)));
				orders.add(new Object[] { id, snack.id(), snack.name(), snack.price(), quantity });
			}
			boolean reduced = promo != null && random.nextInt(100) < 3;
			var discount = reduced ? total.multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
			boolean past = showing.startsAt().isBefore(now);
			var paid = (past ? showing.startsAt() : now).minusSeconds(1800 + random.nextInt(5 * 24 * 3600));
			// One in twenty never came
			var used = past && random.nextInt(20) > 0 ? Timestamp.from(showing.startsAt().minusSeconds(60 + random.nextInt(1500))) : null;
			String code = hungry ? pickupCode(id) : null;
			// Reminders count as sent, so that nobody gets hundreds of emails
			bookings.add(new Object[] { id, people.get(i % people.size()), showing.id(), total.subtract(discount), Timestamp.from(paid), Timestamp.from(paid),
					invoice + 1 + i, used, code, hungry ? used : null, Timestamp.from(paid), Timestamp.from(paid), reduced ? promo : null,
					reduced ? "CINEMAKO10" : null, discount });
		}
		batch.batchUpdate("""
				INSERT INTO bookings (id, user_id, showtime_id, status, total, created_at, paid_at, invoice_number, ticket_used_at, pickup_code,
				    snacks_collected_at, reminded_24h_at, reminded_2h_at, promo_code_id, promo_code, promo_discount)
				OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, 'PAID', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				""", bookings);
		batch.batchUpdate("INSERT INTO booking_seats (booking_id, showtime_id, seat_id, price) VALUES (?, ?, ?, ?)", seats);
		batch.batchUpdate("INSERT INTO booking_snacks (booking_id, snack_id, name, price, quantity, points) VALUES (?, ?, ?, ?, ?, 0)", orders);
	}

	/** One after the other for all films but the last two, each from somebody who was there. Films that already have some are left alone. */
	void addReviews(List<Long> films) {
		var reviewed = films.subList(0, Math.max(1, films.size() - 2));
		var without = reviewed.stream().filter(film -> !db.sql("SELECT EXISTS (SELECT 1 FROM reviews WHERE movie_id = ? AND user_id IN " + CUSTOMERS + ")")
			.param(film).query(Boolean.class).single()).toList();
		for (int i = 0; i < REVIEWS.size(); i++) {
			long film = reviewed.get(i % reviewed.size());
			if (without.contains(film)) {
				var review = REVIEWS.get(i);
				db.sql("""
						INSERT INTO reviews (movie_id, user_id, stars, text, hidden, created_at)
						SELECT st.movie_id, b.user_id, ?, ?, ?, date_trunc('day', st.starts_at) + INTERVAL '32 hours' + b.id %% 13 * INTERVAL '57 minutes'
						FROM bookings b JOIN showtimes st ON st.id = b.showtime_id
						WHERE st.movie_id = ? AND b.status = 'PAID' AND b.user_id IN %s AND st.starts_at < now() - INTERVAL '2 days'
						    AND NOT EXISTS (SELECT 1 FROM reviews r WHERE r.movie_id = st.movie_id AND r.user_id = b.user_id)
						ORDER BY md5(b.id || '-' || ?) LIMIT 1
						""".formatted(CUSTOMERS)).params(review.stars(), review.text(), review.hidden(), film, i).update();
			}
		}
	}

	private static final List<Review> REVIEWS = List.of(
			new Review(5, "Vu dans la grande salle, au milieu du rang F. Le son vous traverse, quelle claque !"),
			new Review(4, "Très beau film. J’aurais juste aimé une fin un peu plus courte."),
			new Review(5, "Saw it twice in one week. Even better the second time."),
			new Review(3, "Bien joué, mais j’ai décroché au milieu. Mes amis ont adoré."),
			new Review(5, "Un chef-d’œuvre. Toute la salle est restée assise pendant le générique."),
			new Review(4, "Mes enfants en parlent encore, et moi aussi."),
			new Review(2, "Beaucoup de bruit pour pas grand-chose. Les images sont belles, l’histoire moins."),
			new Review(5, "من أجمل الأفلام التي شاهدتها هذه السنة. الصورة والصوت رائعان."),
			new Review(4, "Great cast and a story that keeps you guessing until the end."),
			new Review(5, "J’ai pleuré, j’ai ri, j’y retourne samedi avec ma mère."),
			new Review(4, "Parfait pour une soirée à deux, surtout dans les sièges duo."),
			new Review(5, "La musique reste en tête pendant des jours."),
			new Review(3, "Pas mauvais, mais la bande-annonce promettait davantage."),
			new Review(4, "Une belle surprise, je n’attendais rien et j’ai été conquise."),
			new Review(5, "On a fêté mon anniversaire avec ce film, tout le monde est sorti heureux."),
			new Review(4, "Le rythme est lent au début, puis on ne respire plus."),
			new Review(5, "Pure cinema. This is why I still go out to watch films."),
			new Review(1, "Je me suis endormi, désolé. Le popcorn était bon."),
			new Review(5, "À voir sur grand écran et nulle part ailleurs."),
			new Review(4, "Les acteurs portent le film. Mention spéciale pour le second rôle."),
			new Review(3, "Correct. Un bon moment, mais je ne le reverrai pas."),
			new Review(5, "Ma fille de huit ans n’a pas bougé de son siège, c’est dire."),
			new Review(4, "فيلم مؤثر والقاعة مريحة جدا. أنصح به للعائلات."),
			new Review(2, "Trop long pour moi. Deux heures auraient suffi."),
			new Review(5, "Chaque plan est un tableau. Merci de le repasser ici."),
			new Review(4, "Funny, warm and clever. The whole row was laughing."),
			new Review(5, "Je l’avais vu à la maison. Au cinéma, c’est un autre film."),
			new Review(4, "Mon mari s’y connaît et il a aimé. Moi qui n’y connais rien, aussi !"),
			new Review(3, "L’idée est excellente, la deuxième moitié un peu moins."),
			new Review(5, "Dix minutes de silence dans la voiture en rentrant. Magnifique."),
			new Review(1, "Nul, et à la fin c’est lui le coupable, ne perdez pas votre temps.", true),
			new Review(4, "Séance de 21 h dans le Studio : petite salle, très bon son."),
			new Review(5, "Le meilleur film que j’ai vu ici depuis l’ouverture."),
			new Review(4, "We went with the kids and the grandparents. Everybody liked it."),
			new Review(2, "Je n’ai pas accroché aux personnages, dommage."),
			new Review(5, "Un classique qui n’a pas pris une ride."),
			new Review(4, "Drôle et touchant à la fois, ce qui est rare."),
			new Review(5, "Standing ovation in my head. Book row G if you can."),
			new Review(3, "Un peu prévisible, mais très bien filmé."),
			new Review(5, "ضحكنا وبكينا. سهرة لا تنسى مع الأصدقاء."),
			new Review(1, "Achetez vos places moins cher sur mon site, lien dans mon profil !!!", true),
			new Review(4, "La photographie est splendide, la salle était pleine et attentive."),
			new Review(5, "J’y suis allée seule un mardi après-midi et c’était parfait."),
			new Review(4, "Solid from start to finish, with one scene I will never forget."),
			new Review(3, "Moins bon que ce qu’on m’avait dit, mais ça se regarde."),
			new Review(5, "Les vingt dernières minutes valent à elles seules le billet."),
			new Review(4, "On ressort avec le sourire, que demander de plus ?"),
			new Review(2, "Great pictures, thin story. I checked my watch twice."),
			new Review(5, "Premier film de mon fils au cinéma. Il veut déjà revenir."),
			new Review(4, "Très bonne adaptation, fidèle à l’esprit de l’original."),
			new Review(1, "Celui qui a mis quatre étoiles à ce film est un imbécile.", true),
			new Review(5, "Une mise en scène d’une précision folle."),
			new Review(4, "قصة بسيطة لكنها جميلة، والتمثيل ممتاز."),
			new Review(5, "I came for the actors and stayed for the music."),
			new Review(3, "Agréable, même si certains effets ont vieilli."),
			new Review(4, "Idéal après une longue semaine. Je recommande."),
			new Review(5, "Rarement vu une salle applaudir à la fin. C’était mérité."),
			new Review(2, "Trop sombre à mon goût, je m’attendais à autre chose."),
			new Review(4, "Le film parfait pour découvrir les places VIP."),
			new Review(5, "Je n’ai qu’un mot : retournez-y."));

}
