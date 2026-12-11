import { Card, PageHeader } from '../../components/ui/Card';
import { ClausulaAaip } from '../../components/ui/Legal';

/** Resumen de la política de privacidad según docs/04 (Ley 25.326 y Decreto 1558/2001). */
export function PoliticaPrivacidadPage() {
  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader titulo="Política de Privacidad" descripcion="Ley Nacional N.º 25.326 de Protección de Datos Personales y Decreto Reglamentario N.º 1558/2001." />
      <Card className="space-y-4 text-sm leading-relaxed">
        <section>
          <h2 className="font-semibold">Consentimiento (art. 5)</h2>
          <p>Tratamos tus datos solo si prestás tu consentimiento libre, expreso e informado al registrarte. La fecha en que aceptaste queda registrada.</p>
        </section>
        <section>
          <h2 className="font-semibold">Datos que pedimos (art. 4)</h2>
          <p>Solo los necesarios para gestionar tus turnos: nombre completo, email, teléfono y, de forma opcional, DNI. No recolectamos datos sensibles.</p>
        </section>
        <section>
          <h2 className="font-semibold">Finalidad y confidencialidad (arts. 4 y 10)</h2>
          <p>Cada negocio accede únicamente a los datos de los clientes que confirmaron un turno con él. Las carteras de clientes nunca se cruzan entre negocios. Mientras un pago no se acredita, el personal del negocio ve tu nombre enmascarado.</p>
        </section>
        <section>
          <h2 className="font-semibold">Seguridad (art. 9)</h2>
          <p>Las contraseñas se guardan cifradas (BCrypt), el acceso usa tokens firmados y las operaciones irreversibles o que cambian tu credencial te piden la contraseña actual.</p>
        </section>
        <section>
          <h2 className="font-semibold">Tus derechos (arts. 14 y 16)</h2>
          <p>Desde “Mis datos” podés exportar todos tus datos (incluidas las notas internas que cada negocio registró sobre vos), rectificarlos y solicitar su supresión, que anonimiza tu cuenta de forma irreversible conservando solo los registros contables disociados.</p>
        </section>
        <section>
          <h2 className="font-semibold">Aviso del MVP</h2>
          <p>Milo es un proyecto educativo: los pagos y los emails son simulados y no se envían comunicaciones reales.</p>
        </section>
        <ClausulaAaip />
      </Card>
    </div>
  );
}
