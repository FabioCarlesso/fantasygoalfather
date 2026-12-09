import { Link } from 'react-router';
import { PageHeader } from '../components/PageHeader';

export function NotFoundPage() {
  return (
    <>
      <PageHeader title="Página não encontrada">
        Essa jogada não deu certo: o endereço que você abriu não existe.
      </PageHeader>
      <Link
        to="/"
        className="inline-flex min-h-touch items-center rounded-md bg-primary px-5 font-semibold text-on-primary"
      >
        Voltar ao início
      </Link>
    </>
  );
}
