"use client";

import type { ServiceCategory } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { Footer } from "@/shared/layout/footer";
import { ServiceBookingDialogs } from "./service-booking-dialogs";
import { ServiceCatalogListing } from "./service-catalog-listing";
import { useServiceCatalog } from "./use-service-catalog";

type Props = { category: ServiceCategory };

export function ServiceCatalogPage({ category }: Props) {
  const catalog = useServiceCatalog(category);

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <ServiceCatalogListing
        category={category}
        providers={catalog.providers}
        providerResult={catalog.providerResult}
        providerPage={catalog.providerPage}
        setProviderPage={catalog.setProviderPage}
        loading={catalog.loading}
        error={catalog.error}
        search={catalog.search}
        minimumRating={catalog.minimumRating}
        sort={catalog.sort}
        selectedProvider={catalog.selectedProvider}
        onSearchChange={catalog.setSearch}
        onMinimumRatingChange={catalog.setMinimumRating}
        onSortChange={catalog.setSort}
        onSearchSubmit={catalog.submitSearch}
        onReset={catalog.resetFilters}
        onChooseProvider={catalog.chooseProviderFromListing}
      />
      <ServiceBookingDialogs
        provider={catalog.selectedProvider}
        selectedPackage={catalog.selectedPackage}
        visiblePackages={catalog.visiblePackages}
        packagesLoading={catalog.packagesLoading}
        packagesError={catalog.packagesError}
        scheduledAt={catalog.scheduledAt}
        address={catalog.address}
        description={catalog.description}
        confirmOpen={catalog.confirmOpen}
        authPromptOpen={catalog.authPromptOpen}
        bookingError={catalog.bookingError}
        bookingSubmitting={catalog.bookingSubmitting}
        servicePath={catalog.servicePath}
        bookingDialogRef={catalog.bookingDialogRef}
        closeButtonRef={catalog.closeButtonRef}
        onCloseBooking={catalog.closeBooking}
        onPrepareBooking={catalog.prepareBooking}
        onChoosePackage={catalog.choosePackage}
        onScheduledAtChange={catalog.setScheduledAt}
        onAddressChange={catalog.setAddress}
        onDescriptionChange={catalog.setDescription}
        onConfirmBooking={() => void catalog.confirmBooking()}
        onConfirmOpenChange={catalog.setConfirmOpen}
        onAuthPromptOpenChange={catalog.setAuthPromptOpen}
      />
      <Footer />
    </main>
  );
}
