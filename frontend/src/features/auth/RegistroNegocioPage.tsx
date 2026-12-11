import { Store } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { useRegistroNegocio } from '../../api/auth';
import { aApiError } from '../../api/errors';
import { rutaInicioPorRol, useAuth } from '../../auth/useAuth';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { ErrorAlert } from '../../components/ui/Estados';
import { Input, Select, Textarea } from '../../components/ui/Field';
import { ClausulaAaip, ConsentimientoLey25326 } from '../../components/ui/Legal';

const vacio = (s: string) => (s.trim() ? s.trim() : undefined);

export function RegistroNegocioPage() {
  const { usuario, iniciarSesion } = useAuth();
  const navigate = useNavigate();
  const registro = useRegistroNegocio();
  const [negocio, setNegocio] = useState({
    nombre: '',
    rubro: '',
    descripcion: '',
    direccionLocal: '',
    telefono: '',
    email: '',
    cantidadEmpleados: '1',
    duracionDefinidaPorAdmin: 'true',
    cbu: '',
    cbuAlias: '',
  });
  const [admin, setAdmin] = useState({ nombreCompleto: '', email: '', telefono: '', password: '' });
  const [acepto, setAcepto] = useState(false);
  const [errorConsentimiento, setErrorConsentimiento] = useState<string>();

  if (usuario) return <Navigate to={rutaInicioPorRol(usuario.rol)} replace />;

  const errorApi = registro.error ? aApiError(registro.error) : null;
  const setN = (c: keyof typeof negocio) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => setNegocio((f) => ({ ...f, [c]: e.target.value }));
  const setA = (c: keyof typeof admin) => (e: React.ChangeEvent<HTMLInputElement>) => setAdmin((f) => ({ ...f, [c]: e.target.value }));

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!acepto) {
      setErrorConsentimiento('Para registrar el negocio tenés que aceptar la Política de Privacidad (Ley 25.326).');
      return;
    }
    setErrorConsentimiento(undefined);
    registro.mutate(
      {
        nombre: negocio.nombre.trim(),
        rubro: negocio.rubro.trim(),
        descripcion: vacio(negocio.descripcion),
        direccionLocal: negocio.direccionLocal.trim(),
        telefono: vacio(negocio.telefono),
        email: vacio(negocio.email),
        cantidadEmpleados: Number(negocio.cantidadEmpleados) || 1,
        duracionDefinidaPorAdmin: negocio.duracionDefinidaPorAdmin === 'true',
        cbu: vacio(negocio.cbu),
        cbuAlias: vacio(negocio.cbuAlias),
        admin: {
          nombreCompleto: admin.nombreCompleto.trim(),
          email: admin.email.trim(),
          telefono: vacio(admin.telefono),
          password: admin.password,
        },
        aceptoLey25326: true,
      },
      {
        onSuccess: (auth) => {
          iniciarSesion(auth);
          navigate('/admin/negocio', { replace: true, state: { bienvenida: true } });
        },
      },
    );
  };

  return (
    <Card className="mx-auto max-w-3xl">
      <h1 className="text-3xl font-bold tracking-tight md:text-4xl">Registrá tu negocio en Milo</h1>
      <p className="mt-2 text-md text-primary/75">Completá los datos del negocio y los tuyos como administrador. Creás todo en un solo paso; la atención es 100 % presencial en tu local.</p>
      <form onSubmit={onSubmit} className="mt-6 space-y-8" noValidate>
        <fieldset className="grid gap-4 sm:grid-cols-2">
          <legend className="mb-3 flex items-center gap-3 text-xl font-bold">
            <span aria-hidden className="flex size-8 items-center justify-center rounded-full bg-primary text-sm font-bold text-white">1</span>
            Datos del negocio
          </legend>
          <Input etiqueta="Nombre del negocio" required value={negocio.nombre} onChange={setN('nombre')} error={errorApi?.errorDe('nombre')} />
          <Input etiqueta="Rubro" required value={negocio.rubro} onChange={setN('rubro')} error={errorApi?.errorDe('rubro')} />
          <div className="sm:col-span-2">
            <Input etiqueta="Dirección del local" required value={negocio.direccionLocal} onChange={setN('direccionLocal')} error={errorApi?.errorDe('direccionLocal')} ayuda="Es el lugar donde se prestan todos los servicios." />
          </div>
          <div className="sm:col-span-2">
            <Textarea etiqueta="Descripción" value={negocio.descripcion} onChange={setN('descripcion')} maxLength={2000} />
          </div>
          <Input etiqueta="Teléfono del local" type="tel" value={negocio.telefono} onChange={setN('telefono')} error={errorApi?.errorDe('telefono')} />
          <Input etiqueta="Email del local" type="email" value={negocio.email} onChange={setN('email')} error={errorApi?.errorDe('email')} />
          <Input etiqueta="Cantidad de empleados" type="number" min={1} max={1000} value={negocio.cantidadEmpleados} onChange={setN('cantidadEmpleados')} error={errorApi?.errorDe('cantidadEmpleados')} />
          <Select etiqueta="Duración de los servicios" value={negocio.duracionDefinidaPorAdmin} onChange={setN('duracionDefinidaPorAdmin')}>
            <option value="true">Fija por servicio (la define el admin)</option>
            <option value="false">Flexible (la define cada empleado)</option>
          </Select>
          <Input etiqueta="CBU (opcional)" inputMode="numeric" maxLength={22} value={negocio.cbu} onChange={setN('cbu')} error={errorApi?.errorDe('cbu')} ayuda="22 dígitos, sin espacios." />
          <Input etiqueta="Alias (opcional)" value={negocio.cbuAlias} onChange={setN('cbuAlias')} />
        </fieldset>
        <fieldset className="grid gap-4 sm:grid-cols-2">
          <legend className="mb-3 flex items-center gap-3 text-xl font-bold">
            <span aria-hidden className="flex size-8 items-center justify-center rounded-full bg-primary text-sm font-bold text-white">2</span>
            Administrador
          </legend>
          <Input etiqueta="Nombre completo" required value={admin.nombreCompleto} onChange={setA('nombreCompleto')} error={errorApi?.errorDe('admin.nombreCompleto')} />
          <Input etiqueta="Email de acceso" type="email" required autoComplete="email" value={admin.email} onChange={setA('email')} error={errorApi?.errorDe('admin.email')} />
          <Input etiqueta="Teléfono" type="tel" value={admin.telefono} onChange={setA('telefono')} error={errorApi?.errorDe('admin.telefono')} />
          <Input etiqueta="Contraseña" type="password" required autoComplete="new-password" value={admin.password} onChange={setA('password')} error={errorApi?.errorDe('admin.password')} ayuda="Entre 8 y 72 caracteres." />
        </fieldset>
        <Alert tipo="info">Después del alta vas a poder cargar servicios, tu equipo y sus agendas desde el panel de administración.</Alert>
        <ConsentimientoLey25326 contexto="negocio" checked={acepto} onChange={(v) => { setAcepto(v); if (v) setErrorConsentimiento(undefined); }} error={errorConsentimiento ?? errorApi?.errorDe('aceptoLey25326')} />
        <ErrorAlert error={registro.error} titulo="No pudimos registrar el negocio" />
        <Button type="submit" variante="acento" tamanio="lg" className="w-full" cargando={registro.isPending} icono={<Store className="size-5" aria-hidden />}>
          Registrar negocio
        </Button>
        <ClausulaAaip />
      </form>
    </Card>
  );
}
