import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import '@fontsource-variable/plus-jakarta-sans';
import '@fontsource-variable/bricolage-grotesque';
import { App } from './App';
import './index.css';

const raiz = document.getElementById('root');
if (!raiz) {
  throw new Error('No se encontró el elemento #root.');
}

createRoot(raiz).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
