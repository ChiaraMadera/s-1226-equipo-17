import '@testing-library/jest-dom/vitest'
import { afterEach } from 'vitest'

// Matchers de jest-dom (toBeInTheDocument, toBeDisabled...) para todos los tests.
// Los tests de interacción corren en jsdom (comentario `// @vitest-environment jsdom` al inicio del archivo);
// el resto sigue en node. Solo con DOM se desmonta lo renderizado después de cada test.
if (typeof document !== 'undefined') {
  const { cleanup } = await import('@testing-library/react')
  afterEach(cleanup)
}
