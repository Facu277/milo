/**
 * Marca gráfica de los estados vacíos: una franja de agenda con un horario libre (decorativa).
 * Reemplaza a la composición de íconos del diseño anterior.
 */
export function IlustracionMarca() {
  return (
    <div aria-hidden className="flex w-40 flex-col gap-1.5">
      <span className="h-2 w-3/4 rounded-full bg-borde" />
      <span className="h-2 w-full rounded-full border border-dashed border-accent bg-accent-suave" />
      <span className="h-2 w-1/2 rounded-full bg-borde" />
    </div>
  );
}
