import type { Sport } from "../types";
export function SportArt({
  sport,
  large = false,
}: {
  sport: Sport;
  large?: boolean;
}) {
  const racket = sport === "BADMINTON" || sport === "TABLE_TENNIS";
  return (
    <div
      className={`sport-art sport-${sport.toLowerCase()} ${large ? "large" : ""}`}
      aria-hidden="true"
    >
      <svg viewBox="0 0 480 230">
        <defs>
          <pattern
            id={`grid-${sport}`}
            width="32"
            height="32"
            patternUnits="userSpaceOnUse"
          >
            <path
              d="M32 0H0V32"
              fill="none"
              stroke="currentColor"
              strokeOpacity=".08"
            />
          </pattern>
        </defs>
        <rect width="480" height="230" fill={`url(#grid-${sport})`} />
        <g fill="none" stroke="currentColor" strokeWidth="2" opacity=".4">
          <path d="M86 39h308v152H86zM240 39v152" />
          <circle cx="240" cy="115" r="43" />
          {sport === "FOOTBALL" && (
            <path d="M86 78h44v74H86m308-74h-44v74h44" />
          )}
          {sport === "BASKETBALL" && (
            <path d="M86 60a55 55 0 0 1 0 110m308-110a55 55 0 0 0 0 110" />
          )}
          {racket && <path d="M86 78h308M86 152h308M163 39v152M317 39v152" />}
        </g>
        {racket ? (
          <g transform="rotate(-25 280 115)" stroke="currentColor" fill="none">
            <ellipse cx="290" cy="94" rx="30" ry="42" strokeWidth="5" />
            <path d="M290 136v54" strokeWidth="9" />
            <path
              d="M270 65v57m13-67v79m14-79v79m12-68v56M264 79h52m-56 17h59m-55 16h51"
              opacity=".5"
            />
          </g>
        ) : (
          <g
            transform="translate(285 115)"
            stroke="currentColor"
            fill="none"
            strokeWidth="4"
          >
            <circle r="42" />
            {sport === "CRICKET" ? (
              <path d="M-15-39Q18 0-15 39M-6-42Q27 0-6 42" />
            ) : sport === "BASKETBALL" ? (
              <path d="M-42 0h84M0-42v84M-31-29q45 29 0 58M31-29q-45 29 0 58" />
            ) : (
              <>
                <path d="M0-17l17 12-7 20h-20L-17-5zM0-17v-25M17-5l23-8M10 15l16 19M-10 15l-16 19M-17-5l-23-8" />
              </>
            )}
          </g>
        )}
        <text
          x="25"
          y="207"
          fill="currentColor"
          fontSize="12"
          letterSpacing="4"
          fontFamily="Inter, sans-serif"
        >
          CAMPUS SPORT
        </text>
      </svg>
    </div>
  );
}
