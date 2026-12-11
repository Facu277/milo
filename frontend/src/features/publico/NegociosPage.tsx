import { ArrowDown, ArrowRight, CalendarClock, CreditCard, HeartPulse, MapPin, ShieldCheck, Scissors, Sparkles, Store, type LucideIcon } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useNegociosPublicos } from '../../api/publico';
import { clasesBoton } from '../../components/ui/clases';
import { Card, SeccionTitulo } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { IlustracionMarca } from '../../components/ui/Ilustracion';

/** Ícono según el rubro del negocio (solo decorativo). */
function iconoRubro(rubro: string): LucideIcon {
  const r = rubro.toLowerCase();
  if (r.includes('barber') || r.includes('peluq')) return Scissors;
  if (r.includes('estét') || r.includes('estet') || r.includes('belleza') || r.includes('spa')) return Sparkles;
  if (r.includes('kine') || r.includes('salud') || r.includes('médic') || r.includes('fisio')) return HeartPulse;
  return Store;
}

const PASOS = [
  { icono: Store, titulo: 'Elegí el negocio y el servicio', texto: 'Mirá precios y duración antes de decidir.' },
  { icono: CalendarClock, titulo: 'Elegí día, horario y quién te atiende', texto: 'Solo te mostramos horarios libres de verdad.' },
  { icono: CreditCard, titulo: 'Pagá online y listo', texto: 'Te llega el email de confirmación y te esperamos en el local.' },
] as const;

export function NegociosPage() {
  const negocios = useNegociosPublicos();
  return (
    <div className="space-y-12 sm:space-y-16">
      {/* Héroe: base sobria + formas de marca (MASTER §1.5). Los blobs son decorativos y no van detrás del texto chico. */}
      <section className="relative isolate overflow-hidden rounded-card border border-borde bg-white px-6 py-10 shadow-card sm:px-10 sm:py-14">
        <div aria-hidden className="blob-marca absolute -right-28 -top-28 -z-10 hidden size-80 bg-accent/25 sm:block" />
        <div aria-hidden className="blob-marca absolute -bottom-32 -right-8 -z-10 hidden size-72 bg-secondary/20 sm:block" />
        <div className="grid items-center gap-8 md:grid-cols-[1fr_auto]">
          <div className="max-w-2xl">
            <p className="mb-3 inline-flex items-center gap-2 rounded-full bg-accent-suave px-3 py-1 text-sm font-semibold text-accent-strong">
              <Sparkles className="size-4" aria-hidden /> Turnos online, atención en el local
            </p>
            <h1 className="max-w-[20ch] text-4xl font-bold tracking-tight md:text-5xl">Reservá tu turno en pocos pasos</h1>
            <p className="mt-4 max-w-[60ch] text-lg text-primary/75">
              Elegí el negocio, el servicio, quién te atiende y el horario. Pagás online y te esperamos en el local.
            </p>
            <div className="mt-6 flex flex-wrap items-center gap-3">
              <a href="#negocios" className={clasesBoton('acento', 'lg')}>
                Ver negocios
                <ArrowDown className="size-5" aria-hidden />
              </a>
            </div>
            <ul className="mt-6 flex flex-wrap gap-x-6 gap-y-2 text-sm text-primary/75">
              <li className="flex items-center gap-2">
                <ShieldCheck className="size-5 text-accent-strong" aria-hidden /> Reprogramá sin costo hasta 48 hs antes
              </li>
              <li className="flex items-center gap-2">
                <MapPin className="size-5 text-secondary-strong" aria-hidden /> Siempre en el local del negocio
              </li>
            </ul>
          </div>
          <div className="hidden justify-self-center md:block">
            <IlustracionMarca icono={CalendarClock} secundario={Sparkles} tamanio="lg" />
          </div>
        </div>
      </section>

      <section aria-labelledby="como-funciona">
        <SeccionTitulo id="como-funciona" titulo="Cómo funciona en 3 pasos" ayuda="Tardás menos de dos minutos." />
        <ol className="grid gap-4 md:grid-cols-3 [&>li]:min-w-0">
          {PASOS.map((p, i) => {
            const Icono = p.icono;
            return (
              <li key={p.titulo} className="animate-aparecer" style={{ animationDelay: `${i * 40}ms` }}>
                <Card className="flex h-full items-start gap-4">
                  <span className="relative flex size-12 shrink-0 items-center justify-center rounded-full bg-linear-to-br from-accent/25 to-secondary/20" aria-hidden>
                    <Icono className="size-6 text-primary" />
                    <span className="absolute -right-1 -top-1 flex size-6 items-center justify-center rounded-full bg-primary text-xs font-bold text-white">{i + 1}</span>
                  </span>
                  <div>
                    <h3 className="text-lg font-bold">
                      <span className="sr-only">Paso {i + 1}: </span>
                      {p.titulo}
                    </h3>
                    <p className="mt-1 text-md text-primary/75">{p.texto}</p>
                  </div>
                </Card>
              </li>
            );
          })}
        </ol>
      </section>

      <section aria-labelledby="titulo-negocios" id="negocios" className="scroll-mt-24">
        <SeccionTitulo id="titulo-negocios" titulo="Negocios disponibles" ayuda="Tocá “Reservar turno” en el negocio que quieras." />
        <EstadoConsulta
          consulta={negocios}
          vacio={
            <Vacio titulo="Todavía no hay negocios disponibles para reservar." icono={Store}>
              Volvé a pasar en un rato: los negocios aparecen acá apenas se registran.
            </Vacio>
          }
        >
          {(lista) => (
            <ul className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3 [&>li]:min-w-0">
              {lista.map((n, i) => {
                const Icono = iconoRubro(n.rubro);
                return (
                  <li key={n.id} className="animate-aparecer" style={{ animationDelay: `${Math.min(i, 4) * 40}ms` }}>
                    <Card className="flex h-full flex-col transition-shadow duration-200 hover:shadow-card-hover">
                      <div className="flex items-start gap-4">
                        <span className="flex size-14 shrink-0 items-center justify-center rounded-control bg-primary text-accent" aria-hidden>
                          <Icono className="size-7" />
                        </span>
                        <div className="min-w-0">
                          <h3 className="text-xl font-bold leading-snug">{n.nombre}</h3>
                          <p className="mt-1 inline-flex rounded-lg bg-secondary-suave px-2.5 py-0.5 text-sm font-semibold text-secondary-strong">{n.rubro}</p>
                        </div>
                      </div>
                      {n.descripcion && <p className="mt-4 text-md text-primary/75">{n.descripcion}</p>}
                      <p className="mt-4 flex items-start gap-2 text-sm text-primary">
                        <MapPin className="mt-0.5 size-5 shrink-0 text-secondary-strong" aria-hidden />
                        <span>
                          <span className="sr-only">Dirección del local: </span>
                          {n.direccionLocal}
                        </span>
                      </p>
                      <div className="mt-auto pt-5">
                        <Link to={`/negocios/${n.id}`} className={`${clasesBoton('acento')} w-full`}>
                          Reservar turno
                          <span className="sr-only"> en {n.nombre}</span>
                          <ArrowRight className="size-5" aria-hidden />
                        </Link>
                      </div>
                    </Card>
                  </li>
                );
              })}
            </ul>
          )}
        </EstadoConsulta>
      </section>
    </div>
  );
}
