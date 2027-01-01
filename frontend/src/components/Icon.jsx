const paths = {
  file: 'M6 2h8l5 5v15H5V2h1m8 0v6h5M8 13l3 3 5-5',
  shield: 'M12 2 3.5 5v6c0 5 4 9 8.5 11 4.5-2 8.5-6 8.5-11V5zM8.5 12l2.5 2.5 5-5',
  book: 'M12 6Q8 3 2 4.5v15Q8 18 12 21q4-3 10-1.5v-15Q16 3 12 6Zm0 0v15',
  layers: 'm2 7 10-5 10 5-10 5zM2 12l10 5 10-5M2 17l10 5 10-5',
  arrow: 'M3 12h17m-7-7 7 7-7 7',
  check: 'm5 12 4 4L19 6',
  lock: 'M6 10h12q2 0 2 2v7q0 2-2 2H6q-2 0-2-2v-7q0-2 2-2M7 10V7a5 5 0 0 1 10 0v3m-5 4v3',
  alert: 'M12 8v5m0 3v.2M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0',
  rental: 'm2 11 10-9 10 9M5 9v12h5v-7h4v7h5V9',
  services: 'M5 19l4-1L21 6l-3-3L6 15zM4 22h16',
  employment: 'M2 7h20v14H2zM8 7V3h8v4M2 11q10 5 20 0M12 12v4',
  purchase: 'M4 8h16l1 13H3zM8 10V6a4 4 0 0 1 8 0v4',
}
export default function Icon({ name, size = 20 }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.75"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={paths[name]} />
    </svg>
  )
}
