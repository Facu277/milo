import { ArrowRight, MapPin, Store } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useNegociosPublicos } from '../../api/publico';
import { clasesBoton } from '../../components/ui/clases';
import { Card, PageHeader } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';

export function NegociosPage() {
  const negocios = useNegociosPublicos();
  return (
    <div>
      <PageHeader titulo="Reservá tu turno" descripcion="Elegí el negocio, el servicio, quién te atiende y el horario. Pagás online y te esperamos en el local." />
      <EstadoConsulta consulta={negocios} vacio={<Vacio titulo="Todavía no hay negocios disponibles para reservar." />}>
        {(lista) => (
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {lista.map((n) => (
              <li key={n.id}>
                <Card className="flex h-full flex-col">
                  <div className="flex items-start gap-3">
                    <span className="rounded-lg bg-primary p-2 text-accent">
                      <Store className="size-5" aria-hidden />
                    </span>
                    <div className="min-w-0">
                      <h2 className="font-semibold">{n.nombre}</h2>
                      <p className="text-xs text-primary/70">{n.rubro}</p>
                    </div>
                  </div>
                  {n.descripcion && <p className="mt-3 text-sm text-primary/80">{n.descripcion}</p>}
                  <p className="mt-3 flex items-start gap-1.5 text-sm text-primary/80">
                    <MapPin className="mt-0.5 size-4 shrink-0 text-secondary-strong" aria-hidden />
                    <span>
                      <span className="sr-only">Dirección del local: </span>
                      {n.direccionLocal}
                    </span>
                  </p>
                  <div className="mt-auto pt-4">
                    <Link to={`/negocios/${n.id}`} className={`${clasesBoton('acento')} w-full`}>
                      Ver servicios y reservar
                      <ArrowRight className="size-4" aria-hidden />
                    </Link>
                  </div>
                </Card>
              </li>
            ))}
          </ul>
        )}
      </EstadoConsulta>
    </div>
  );
}
