import { API_URL } from '../api.js'
import { stillUrl, youtubeId } from '../format.js'

const image = (id) => `${API_URL}/api/movies/images/${id}`

/** The widest picture we have of a film, or undefined. */
// oxlint-disable-next-line react/only-export-components -- one small helper, not worth a file
export const backdropUrl = (movie) => (movie.backdropImageId ? image(movie.backdropImageId) : stillUrl(movie))

/** The film's own poster, or undefined. */
// oxlint-disable-next-line react/only-export-components -- one small helper, not worth a file
export const posterUrl = (movie) => movie.posterUrl ?? (movie.posterImageId ? image(movie.posterImageId) : undefined)

/** Decorative: the title is always next to it. */
export function Backdrop({ movie, className = '' }) {
  const url = backdropUrl(movie)
  // Trailers below HD have no large frames, but every video has this thumbnail
  function showThumbnail({ currentTarget: img }) {
    const id = youtubeId(movie.trailerUrl)
    const thumbnail = `https://i.ytimg.com/vi/${id}/hqdefault.jpg`
    if (id && img.src !== thumbnail) img.src = thumbnail
  }
  return <div className={`backdrop ${className}`}>{url && <img key={url} src={url} alt="" onError={showThumbnail} />}</div>
}

/** A 2:3 poster. Without one, the title is set over a frame of the film. */
export function Poster({ movie, className = '' }) {
  const url = posterUrl(movie)
  return (
    <div className={`poster ${className}`}>
      {url ? <img src={url} alt="" loading={'lazy'} /> : (
        <>
          <Backdrop movie={movie} />
          <span className="poster-title display" aria-hidden="true">{movie.title}</span>
        </>
      )}
    </div>
  )
}
