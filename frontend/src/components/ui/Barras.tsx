/** Barras horizontales simples (sin librería de gráficos) con etiqueta y valor accesibles. */
export function Barras({
  datos,
  formato = (v) => String(v),
  tono = 'bg-secondary',
}: {
  datos: { etiqueta: string; valor: number }[];
  formato?: (v: number) => string;
  tono?: string;
}) {
  const max = Math.max(1, ...datos.map((d) => d.valor));
  if (datos.length === 0) return <p className="text-sm text-primary/70">Sin datos en el período.</p>;
  return (
    <ul className="space-y-3">
      {datos.map((d) => (
        <li key={d.etiqueta} className="text-sm">
          <div className="flex justify-between gap-2">
            <span className="truncate">{d.etiqueta}</span>
            <span className="font-semibold tabular-nums">{formato(d.valor)}</span>
          </div>
          <div className="mt-1.5 h-2.5 overflow-hidden rounded-full bg-primary/10" aria-hidden>
            <div className={`h-2.5 rounded-full ${tono}`} style={{ width: `${(d.valor / max) * 100}%` }} />
          </div>
        </li>
      ))}
    </ul>
  );
}
