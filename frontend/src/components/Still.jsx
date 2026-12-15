import { stillUrl, youtubeId } from '../format.js'

/** A film still cropped to a wide screen. Decorative: the title is always next to it. */
export default function Still({ movie, className = '' }) {
  const url = stillUrl(movie)
  // Trailers below HD have no large frames, but every video has this thumbnail
  function showThumbnail({ currentTarget: img }) {
    const thumbnail = `https://i.ytimg.com/vi/${youtubeId(movie.trailerUrl)}/hqdefault.jpg`
    if (img.src !== thumbnail) img.src = thumbnail
  }
  return <div className={`still ${className}`}>{url && <img key={url} src={url} alt="" onError={showThumbnail} />}</div>
}
