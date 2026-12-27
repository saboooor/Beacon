/// <reference types="@qwik.dev/core" />
/// <reference types="@qwik.dev/router" />
/// <reference types="vite/client" />

declare module '*.png?w=96&format=webp' {
  const url: string;
  export default url;
}
