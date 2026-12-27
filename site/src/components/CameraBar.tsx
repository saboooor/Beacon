import { component$ } from '@qwik.dev/core';
import { count, light } from '~/lights';

// Pixel 11 Pro proportions from DeviceHero. The clipped body leaves the LEDs in focus.
export const CameraBar = component$(() => (
  <svg
    viewBox="0 0 560 327"
    fill="none"
    aria-hidden="true"
    class="w-full overflow-visible"
  >
    <defs>
      <linearGradient id="edge" x2="1" y2=".3">
        <stop stop-color="#5f7593" />
        <stop offset=".12" stop-color="#daeaf8" />
        <stop offset=".26" stop-color="#6a768b" />
        <stop offset=".72" stop-color="#303b54" />
        <stop offset=".93" stop-color="#8c9db3" />
        <stop offset="1" stop-color="#354962" />
      </linearGradient>
      <linearGradient id="glass" x2=".5" y2="1">
        <stop stop-color="#42526a" />
        <stop offset=".6" stop-color="#232d41" />
        <stop offset="1" stop-color="#131c2c" />
      </linearGradient>
      <linearGradient id="visor" x2=".12" y2="1">
        <stop stop-color="#263748" />
        <stop offset=".4" stop-color="#080d18" />
        <stop offset="1" stop-color="#111927" />
      </linearGradient>
      <radialGradient id="lens">
        <stop stop-color="#060a13" />
        <stop offset=".4" stop-color="#06203b" />
        <stop offset=".52" stop-color="#283b52" />
        <stop offset=".57" stop-color="#080c16" />
        <stop offset=".83" stop-color="#182033" />
        <stop offset="1" stop-color="#080b10" />
      </radialGradient>
      <linearGradient id="bottom" x2="0" y2="1">
        <stop offset=".61" stop-color="white" />
        <stop offset="1" stop-color="white" stop-opacity="0" />
      </linearGradient>
      <mask id="fade">
        <rect width="560" height="330" fill="url(#bottom)" />
      </mask>
      <filter id="diffuser" x="-300%" y="-300%" width="700%" height="700%">
        <feGaussianBlur stdDeviation="6" />
      </filter>
      <filter id="halo" x="-300%" y="-300%" width="700%" height="700%">
        <feGaussianBlur stdDeviation="17" />
      </filter>
      <g id="optics">
        <circle
          r="37"
          fill="url(#lens)"
          stroke="url(#edge)"
          stroke-width="1.4"
        />
        <circle r="31" stroke="#445065" stroke-opacity=".42" />
        <circle r="26" stroke="#030811" stroke-width="3.5" />
        <circle r="10" fill="#040918" />
        <ellipse
          cx="-9"
          cy="-12"
          rx="5"
          ry="2.6"
          fill="#98c9ef"
          opacity=".47"
          transform="rotate(-28)"
        />
        <circle cx="10" cy="7" r="3" fill="#8057df" opacity=".4" />
        <path
          d="M-18 -9 Q -8 -25 9 -18"
          stroke="#a5fbff"
          stroke-opacity=".3"
          stroke-linecap="round"
          stroke-width="2"
        />
      </g>
    </defs>
    <g mask="url(#fade)">
      <g transform="rotate(-9 280 164)">
        <rect
          x="32"
          y="39"
          width="496"
          height="840"
          rx="77"
          fill="url(#edge)"
        />
        <rect
          x="36"
          y="43"
          width="488"
          height="830"
          rx="73"
          fill="url(#glass)"
          stroke="#152232"
          stroke-width="2.2"
        />
        <path
          d="M120 39v7 M440 39v7 M32 201h5 M523 201h5"
          stroke="#172136"
          stroke-width="4"
        />
        <rect
          x="56"
          y="125"
          width="448"
          height="124"
          rx="62"
          fill="#040914"
          opacity=".6"
          filter="url(#diffuser)"
        />
        <rect
          x="56"
          y="115"
          width="448"
          height="124"
          rx="62"
          fill="url(#edge)"
          stroke="#8196b7"
        />
        <rect
          x="61"
          y="119"
          width="438"
          height="114"
          rx="57"
          fill="url(#visor)"
          stroke="#131b29"
          stroke-width="2"
        />
        <use href="#optics" x="120" y="176" />
        <use href="#optics" x="201" y="176" />
        <use href="#optics" x="282" y="176" />
        <rect
          x="361"
          y="134"
          width="15"
          height="15"
          rx="4"
          fill="#242e3e"
          stroke="#374253"
        />
        <circle cx="368" cy="141" r="4" fill="#0e1423" />
        <circle cx="345" cy="176" r="3.4" fill="#050813" stroke="#374253" />
        <circle cx="370" cy="202" r="2" fill="#060812" />
        <g transform="translate(416 176)">
          <circle r="44" stroke="#56657c" stroke-width=".7" />
          <circle
            r="41"
            fill="#1a2232"
            stroke="url(#edge)"
            stroke-width="1.5"
          />
          <circle r="15" fill="#111825" stroke="#313e53" />
          {Array.from({ length: count }, (_, index) => {
            const angle = (index / count) * 2 * Math.PI;
            const x = 26 * Math.sin(angle);
            const y = -26 * Math.cos(angle);
            return (
              <g key={index} transform={`translate(${x} ${y})`}>
                <circle r="7.9" fill="#35404c" stroke="#060914" />
                <g
                  data-led={index}
                  style={light('rainbow', index, 0)}
                  fill="currentColor"
                >
                  <circle r="21" opacity=".65" filter="url(#halo)" />
                  <circle r="11" filter="url(#diffuser)" />
                  <circle r="7.6" />
                  <circle r="5.5" fill="white" opacity=".8" />
                </g>
              </g>
            );
          })}
        </g>
        <path
          d="M107 122h335q37 0 51 36"
          stroke="white"
          stroke-opacity=".14"
          stroke-width="1.4"
          stroke-linecap="round"
        />
      </g>
    </g>
  </svg>
));
