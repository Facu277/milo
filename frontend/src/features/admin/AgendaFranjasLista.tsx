import { Pencil, Trash2 } from 'lucide-react';
import type { AgendaFranja } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { DIAS_SEMANA, formatHora } from '../../lib/format';

/** Franjas agrupadas por día de la semana (lunes a domingo). */
export function AgendaFranjasLista({
  franjas,
  mostrarEmpleado,
  onEditar,
  onEliminar,
  eliminando,
}: {
  franjas: AgendaFranja[];
  mostrarEmpleado: boolean;
  onEditar: (f: AgendaFranja) => void;
  onEliminar: (f: AgendaFranja) => void;
  eliminando: boolean;
}) {
  const porDia = [1, 2, 3, 4, 5, 6, 7]
    .map((d) => ({
      dia: d,
      franjas: franjas.filter((f) => f.diaSemana === d).sort((a, b) => a.horaInicio.localeCompare(b.horaInicio)),
    }))
    .filter((g) => g.franjas.length > 0);

  return (
    <div className="grid gap-5 md:grid-cols-2 xl:grid-cols-3">
      {porDia.map((g) => (
        <Card key={g.dia}>
          <h2 className="mb-2 flex items-center gap-2 text-xl font-bold">
            <span aria-hidden className="size-2.5 rounded-full bg-accent" />
            {DIAS_SEMANA[g.dia]}
          </h2>
          <ul className="divide-y divide-primary/10">
            {g.franjas.map((f) => (
              <li key={f.id} className="flex items-start justify-between gap-3 py-3 text-md">
                <div className="min-w-0">
                  <p className="font-bold">
                    {formatHora(f.horaInicio)} a {formatHora(f.horaFin)} hs
                  </p>
                  {mostrarEmpleado && <p className="text-sm font-semibold">{f.empleadoNombre}</p>}
                  <p className="text-sm text-primary/75">
                    {f.servicioNombre ?? 'Todos sus servicios'} · {f.duracionEfectivaMinutos ? `${f.duracionEfectivaMinutos} min` : 'según servicio'} · intervalo {f.intervaloMinutos} min
                  </p>
                </div>
                <div className="flex shrink-0 gap-1">
                  <Button variante="fantasma" tamanio="sm" aria-label={`Editar franja de ${DIAS_SEMANA[f.diaSemana]} ${formatHora(f.horaInicio)}`} onClick={() => onEditar(f)}>
                    <Pencil className="size-4" aria-hidden />
                  </Button>
                  <Button
                    variante="fantasma"
                    tamanio="sm"
                    className="text-danger-strong"
                    disabled={eliminando}
                    aria-label={`Eliminar franja de ${DIAS_SEMANA[f.diaSemana]} ${formatHora(f.horaInicio)}`}
                    onClick={() => onEliminar(f)}
                  >
                    <Trash2 className="size-4" aria-hidden />
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        </Card>
      ))}
    </div>
  );
}
