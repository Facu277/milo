import { Link } from 'react-router-dom';
import { useNegociosPublicos } from '../../api/publico';
import { clasesBoton } from '../../components/ui/clases';
import { SeccionTitulo } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';

const PASOS = [
  { titulo: 'Elegí el negocio y el servicio', texto: 'Ves el precio y la duración antes de decidir.' },
  { titulo: 'Elegí día, horario y quién te atiende', texto: 'Solo aparecen los horarios que están libres.' },
  { titulo: 'Pagá online', texto: 'Te llega el email de confirmación y te esperamos en el local.' },
] as const;

/**
 * Agenda de ejemplo del héroe (decorativa). Animación 2 (turno-llenar): los turnos ocupan su
 * franja uno tras otro al cargar la página; el horario libre queda marcado al final.
 */
const AGENDA_DEMO = [
  { hora: '09:00', texto: 'Corte clásico', ancho: 'w-[62%]', tono: 'bg-primary text-white' },
  { hora: '10:00', texto: 'Limpieza facial', ancho: 'w-[88%]', tono: 'bg-secondary-suave text-secondary-strong' },
  { hora: '11:00', texto: 'Libre 11:30', ancho: 'w-[48%]', tono: 'libre' },
  { hora: '12:00', texto: 'Fade y barba', ancho: 'w-[74%]', tono: 'bg-primary text-white' },
  { hora: '13:00', texto: 'Sesión de kinesiología', ancho: 'w-full', tono: 'bg-accent-suave text-accent-strong' },
] as const;

function AgendaHeroe() {
  return (
    <div aria-hidden className="w-full max-w-sm rounded-card border border-borde bg-white p-5 shadow-card-hover">
      <div className="flex items-baseline justify-between border-b border-borde pb-3">
        <p className="font-display text-xl font-bold">Hoy</p>
        <p className="text-sm text-primary/75">5 turnos</p>
      </div>
      <ul className="mt-1">
        {AGENDA_DEMO.map((t, i) => (
          <li key={t.hora} className="flex h-14 items-center gap-4 border-b border-borde last:border-b-0">
            <span className="w-12 shrink-0 font-display text-sm font-semibold tabular-nums text-primary/75">{t.hora}</span>
            <span
              className={`${t.ancho} origin-left animate-turno-llenar truncate rounded-md px-3 py-2 text-sm font-semibold ${
                t.tono === 'libre' ? 'border border-dashed border-accent-strong bg-white text-accent-strong' : t.tono
              }`}
              style={{ animationDelay: `${300 + (t.tono === 'libre' ? AGENDA_DEMO.length : i) * 140}ms` }}
            >
              {t.texto}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}

export function NegociosPage() {
  const negocios = useNegociosPublicos();
  return (
    <div className="space-y-16 sm:space-y-20">
      <section className="grid items-center gap-10 pt-2 md:grid-cols-[minmax(0,1fr)_auto] md:gap-12 lg:pt-8">
        <div className="max-w-2xl">
          <h1 className="max-w-[16ch] text-4xl font-extrabold md:text-5xl lg:text-6xl">Reservá tu turno y pagalo en el momento</h1>
          <p className="mt-5 max-w-[52ch] text-lg text-primary/75">
            Elegí el negocio, el servicio, quién te atiende y el horario. Pagás online y te esperamos en el local.
          </p>
          <div className="mt-8 flex flex-wrap items-center gap-x-6 gap-y-3">
            <a href="#negocios" className={clasesBoton('acento', 'lg')}>
              Ver negocios
            </a>
            <p className="text-sm text-primary/75">Reprogramás sin costo hasta 48 hs antes.</p>
          </div>
        </div>
        <div className="flex justify-center md:justify-end">
          <AgendaHeroe />
        </div>
      </section>

      <section aria-labelledby="como-funciona" className="border-t border-borde pt-10">
        <SeccionTitulo id="como-funciona" titulo="Cómo funciona" ayuda="Tardás menos de dos minutos." />
        <ol className="mt-6 grid gap-8 md:grid-cols-3 [&>li]:min-w-0">
          {PASOS.map((p, i) => (
            <li key={p.titulo} className="flex gap-4">
              <span aria-hidden className="font-display text-4xl font-bold leading-none text-accent-strong tabular-nums">
                {i + 1}
              </span>
              <div>
                <h3 className="text-lg font-bold">
                  <span className="sr-only">Paso {i + 1}: </span>
                  {p.titulo}
                </h3>
                <p className="mt-1 text-md text-primary/75">{p.texto}</p>
              </div>
            </li>
          ))}
        </ol>
      </section>

      <section aria-labelledby="titulo-negocios" id="negocios" className="scroll-mt-24 border-t border-borde pt-10">
        <SeccionTitulo id="titulo-negocios" titulo="Negocios disponibles" ayuda="Elegí dónde querés atenderte." />
        <EstadoConsulta
          consulta={negocios}
          vacio={
            <Vacio titulo="Todavía no hay negocios disponibles para reservar.">
              Volvé a pasar en un rato: los negocios aparecen acá apenas se registran.
            </Vacio>
          }
        >
          {(lista) => (
            <ul className="mt-2 divide-y divide-borde overflow-hidden rounded-card border border-borde bg-white">
              {lista.map((n) => (
                <li key={n.id} className="grid gap-4 p-5 transition-colors hover:bg-base sm:p-6 md:grid-cols-[minmax(0,1fr)_auto] md:items-center md:gap-8">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
                      <h3 className="text-2xl font-bold">{n.nombre}</h3>
                      <p className="text-sm font-semibold text-secondary-strong">{n.rubro}</p>
                    </div>
                    {n.descripcion && <p className="mt-2 max-w-[64ch] text-md text-primary/75">{n.descripcion}</p>}
                    <p className="mt-2 text-sm text-primary">
                      <span className="sr-only">Dirección del local: </span>
                      {n.direccionLocal}
                    </p>
                  </div>
                  <Link to={`/negocios/${n.id}`} className={`${clasesBoton('acento')} w-full md:w-auto`}>
                    Reservar turno
                    <span className="sr-only"> en {n.nombre}</span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </EstadoConsulta>
      </section>
    </div>
  );
}
