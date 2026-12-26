import { Suspense } from "react";
import { notFound } from "next/navigation";
import { ServiceCatalogPage } from "@/features/catalog/view/service-catalog-page";
import { fetchActiveCategory } from "@/lib/catalog-server";
import { Skeleton } from "@/shared/ui/skeleton";

type Props = {
  params: Promise<{ category: string }>;
};

export default function ServiceCategoryRoute({ params }: Props) {
  return (
    <Suspense
      fallback={
        <div
          className="min-h-screen bg-bg p-6"
          role="status"
          aria-label="Đang tải dịch vụ"
        >
          <Skeleton className="mx-auto mt-12 h-48 max-w-5xl" />
        </div>
      }
    >
      <ResolvedServiceCategory params={params} />
    </Suspense>
  );
}

async function ResolvedServiceCategory({ params }: Props) {
  const { category: id } = await params;
  const category = await fetchActiveCategory(id);
  if (!category) notFound();
  return <ServiceCatalogPage category={category} />;
}
