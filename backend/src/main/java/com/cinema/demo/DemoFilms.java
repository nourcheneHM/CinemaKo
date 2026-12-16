package com.cinema.demo;

import java.util.List;

/** The films the seed adds to the eight that every database starts with. Their texts are translated in the locales of the website. */
final class DemoFilms {

	/** comingIn is the number of days until the release, or null for a film that is on show. */
	record Film(String title, String description, String genre, int minutes, String moods, long tmdbId, String youtubeId, Integer comingIn) {
	}

	static final List<Film> FILMS = List.of(
			new Film("La La Land", "A pianist and an actress fall in love while chasing their dreams in Los Angeles.", "Romance", 129, "DATE_NIGHT,CRY", 313369, "0pdqf4P9MB8", null),
			new Film("The Grand Budapest Hotel", "A legendary concierge and his lobby boy are caught up in the theft of a priceless painting.", "Comedy", 100, "LAUGH,DATE_NIGHT", 120467, "1Fg5iWmQjwk", null),
			new Film("Whiplash", "A young drummer is pushed to his limits by a merciless teacher.", "Drama", 107, "THRILL", 244786, "Q7kZy3T6vRM", null),
			new Film("Coco", "A boy who dreams of music finds himself in the Land of the Dead.", "Animation", 105, "FAMILY,CRY", 354912, "Rvr68u6k5sI", null),
			new Film("Paddington 2", "A polite bear must clear his name after a precious book is stolen.", "Comedy", 104, "FAMILY,LAUGH", 346648, "07Um1PY_P4o", null),
			new Film("Knives Out", "A detective questions an eccentric family after the death of a famous novelist.", "Thriller", 131, "THRILL,LAUGH", 546554, "qGqiHJTsRkQ", null),
			new Film("Get Out", "A weekend with his girlfriend’s parents turns into a nightmare for a young photographer.", "Horror", 104, "THRILL", 419430, "sRfnevzM9kQ", null),
			new Film("Amélie", "A shy waitress in Montmartre decides to change the lives of the people around her.", "Romance", 122, "DATE_NIGHT,LAUGH", 194, "Py7cDXQae2U", null),
			new Film("Top Gun: Maverick", "A veteran pilot trains a new generation for a mission nobody has ever survived.", "Action", 131, "THRILL,DATE_NIGHT", 361743, "giXco2jaZ_4", null),
			new Film("Inside Out 2", "Riley becomes a teenager, and new emotions take over the control room.", "Animation", 97, "FAMILY,LAUGH,CRY", 1022789, "LEjhY15eCx0", null),
			new Film("The Dark Knight", "Batman faces the Joker, a criminal who wants to plunge Gotham into chaos.", "Action", 152, "THRILL", 155, "jXAYAN6jO5k", null),
			new Film("Spirited Away", "A girl enters a world of spirits and must work in a bathhouse to save her parents.", "Animation", 125, "FAMILY,CRY", 129, "GAp2_0JJskk", null),
			new Film("The Wild Robot", "A robot stranded on an island learns to live with the animals and raises a gosling.", "Animation", 102, "FAMILY,CRY", 1184918, "67vbA5ZJdKQ", 6),
			new Film("Wicked", "Two young witches become friends long before the world calls one of them wicked.", "Adventure", 162, "FAMILY,DATE_NIGHT", 402431, "6COmYeLsz4c", 13),
			new Film("Gladiator II", "Years after Maximus, a prisoner of Rome must fight in the Colosseum.", "Action", 148, "THRILL", 558449, "4rgYUipGJNo", 20),
			new Film("Past Lives", "Two childhood friends meet again in New York after twenty years apart.", "Romance", 106, "DATE_NIGHT,CRY", 666277, "kA244xewjcI", 27),
			new Film("Arrival", "A linguist must learn to speak with visitors from another world before war breaks out.", "Science fiction", 116, "THRILL,CRY", 329865, "tFMo3UJ4B4g", 41));

	private DemoFilms() {
	}

}
