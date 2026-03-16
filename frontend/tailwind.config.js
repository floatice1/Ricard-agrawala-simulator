/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        appBg: '#0F172A',
        appSurface: '#1E293B',
        appAccent: '#6366F1'
      },
      fontFamily: {
        ui: ['Sora', 'ui-sans-serif', 'system-ui'],
        mono: ['JetBrains Mono', 'ui-monospace', 'SFMono-Regular', 'Menlo', 'monospace']
      },
      keyframes: {
        pulseSoft: {
          '0%, 100%': { opacity: '1' },
          '50%': { opacity: '0.55' }
        },
        glow: {
          '0%, 100%': { boxShadow: '0 0 0 0 rgba(16,185,129,0)' },
          '50%': { boxShadow: '0 0 0 6px rgba(16,185,129,0.15)' }
        }
      },
      animation: {
        pulseSoft: 'pulseSoft 1.2s ease-in-out infinite',
        glow: 'glow 1.2s ease-in-out infinite'
      }
    }
  },
  plugins: []
};

