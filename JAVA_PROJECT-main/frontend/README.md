# FitPulse Frontend Client

React 19 + TypeScript + Vite 8 + Tailwind CSS v4 + Three.js WebGL client for the FitPulse platform.

## Directory Structure

```text
frontend/
├── public/          # Static icons and public assets
├── src/
│   ├── assets/      # Visual assets
│   ├── components/  # Reusable UI & Three.js 3D WebGL components
│   ├── context/     # Auth and client state providers
│   ├── pages/       # Athlete and Admin dashboard views
│   ├── services/    # Typed REST API client
│   └── types/       # Shared TypeScript interfaces
├── index.html
├── package.json
├── tsconfig.json
└── vite.config.ts
```

## Scripts

```bash
npm install
npm run dev      # Start Vite dev server on http://localhost:5173
npm run lint     # Run Oxlint checks
npm run build    # Type-check and build production bundle into dist/
npm run preview  # Preview built bundle locally
```

## Environment Variables
Configure `VITE_API_URL` (see `.env.example`) when targeting a remote API origin.
