import {
  BrowserRouter,
  HashRouter,
  Navigate,
  Route,
  Routes,
} from "react-router-dom";
import { AuthProvider } from "./auth/AuthContext";
import { DEMO_MODE } from "./shared/demo/demoMode";
import { Layout } from "./ui/components/Layout/Layout";
import {
  RequireAdmin,
  RequireAuth,
  RequireOpsStaff,
} from "./ui/components/RouteGuard/RouteGuards";
import { I18nProvider } from "./ui/i18n/I18nProvider";
import { AdminAdsPage } from "./ui/pages/AdminAdsPage/AdminAdsPage";
import { AdminAuthVerificationPage } from "./ui/pages/AdminAuthVerificationPage/AdminAuthVerificationPage";
import { AdminBackendToolsPage } from "./ui/pages/AdminBackendToolsPage/AdminBackendToolsPage";
import { ROUTED_TOOL_ITEMS } from "./ui/pages/AdminBackendToolsPage/tempToolMenu";
import { AdminBannersPage } from "./ui/pages/AdminBannersPage/AdminBannersPage";
import { AdminBillingPage } from "./ui/pages/AdminBillingPage/AdminBillingPage";
import { AdminEventDetailPage } from "./ui/pages/AdminEventDetailPage/AdminEventDetailPage";
import { AdminEventEditorPage } from "./ui/pages/AdminEventEditorPage/AdminEventEditorPage";
import { AdminEventExternalIdsPage } from "./ui/pages/AdminEventExternalIdsPage/AdminEventExternalIdsPage";
import { AdminEventMetaDeadLettersPage } from "./ui/pages/AdminEventMetaDeadLettersPage/AdminEventMetaDeadLettersPage";
import { AdminEventSearchPage } from "./ui/pages/AdminEventSearchPage/AdminEventSearchPage";
import { AdminEventsPage } from "./ui/pages/AdminEventsPage/AdminEventsPage";
import { AdminGlowCommunityReportsPage } from "./ui/pages/AdminGlowCommunityReportsPage/AdminGlowCommunityReportsPage";
import { AdminGlowRecommendationPage } from "./ui/pages/AdminGlowRecommendationPage/AdminGlowRecommendationPage";
import { AdminIssueArticleEditorPage } from "./ui/pages/AdminIssueArticleEditorPage/AdminIssueArticleEditorPage";
import { AdminIssueArticlePage } from "./ui/pages/AdminIssueArticlePage/AdminIssueArticlePage";
import { AdminIssueArticlesPage } from "./ui/pages/AdminIssueArticlesPage/AdminIssueArticlesPage";
import { AdminIssueVolumeEditorPage } from "./ui/pages/AdminIssueVolumeEditorPage/AdminIssueVolumeEditorPage";
import { AdminIssuesPage } from "./ui/pages/AdminIssuesPage/AdminIssuesPage";
import { AdminLuckyDrawsPage } from "./ui/pages/AdminLuckyDrawsPage/AdminLuckyDrawsPage";
import { AdminNewsletterDetailPage } from "./ui/pages/AdminNewsletterDetailPage/AdminNewsletterDetailPage";
import { AdminNewsletterEditorPage } from "./ui/pages/AdminNewsletterEditorPage/AdminNewsletterEditorPage";
import { AdminNewslettersPage } from "./ui/pages/AdminNewslettersPage/AdminNewslettersPage";
import { AdminNoticeDetailPage } from "./ui/pages/AdminNoticeDetailPage/AdminNoticeDetailPage";
import { AdminNoticeEditorPage } from "./ui/pages/AdminNoticeEditorPage/AdminNoticeEditorPage";
import { AdminNoticesPage } from "./ui/pages/AdminNoticesPage/AdminNoticesPage";
import { AdminOpsChangesPage } from "./ui/pages/AdminOpsChangesPage/AdminOpsChangesPage";
import { AdminOptionEditorPage } from "./ui/pages/AdminOptionEditorPage/AdminOptionEditorPage";
import { AdminOptionsPage } from "./ui/pages/AdminOptionsPage/AdminOptionsPage";
import { AdminWishCategoriesPage } from "./ui/pages/AdminWishCategoriesPage/AdminWishCategoriesPage";
import { AdminArchiveDeadLettersPage } from "./ui/pages/AdminArchiveDeadLettersPage/AdminArchiveDeadLettersPage";
import { AdminArchiveSchoolsPage } from "./ui/pages/AdminArchiveSchoolsPage/AdminArchiveSchoolsPage";
import { AdminArchiveSearchPage } from "./ui/pages/AdminArchiveSearchPage/AdminArchiveSearchPage";
import { AdminPartnersPage } from "./ui/pages/AdminPartnersPage/AdminPartnersPage";
import { AdminPaymentsPage } from "./ui/pages/AdminPaymentsPage/AdminPaymentsPage";
import { AdminPopupsPage } from "./ui/pages/AdminPopupsPage/AdminPopupsPage";
import { AdminProductEditorPage } from "./ui/pages/AdminProductEditorPage/AdminProductEditorPage";
import { AdminProductRedirect } from "./ui/pages/AdminProductEditorPage/AdminProductRedirect";
import { AdminProductQnasPage } from "./ui/pages/AdminProductQnasPage/AdminProductQnasPage";
import { AdminProductsPage } from "./ui/pages/AdminProductsPage/AdminProductsPage";
import { AdminReservationsPage } from "./ui/pages/AdminReservationsPage/AdminReservationsPage";
import { AdminReviewsPage } from "./ui/pages/AdminReviewsPage/AdminReviewsPage";
import { AdminSchedulesPage } from "./ui/pages/AdminSchedulesPage/AdminSchedulesPage";
import { AdminServerStatusPage } from "./ui/pages/AdminServerStatusPage/AdminServerStatusPage";
import { AdminSlotsPage } from "./ui/pages/AdminSlotsPage/AdminSlotsPage";
import { AdminMailLogDetailPage } from "./ui/pages/AdminSubscriptionsPage/AdminMailLogDetailPage";
import { AdminSubscriptionDispatchDetailPage } from "./ui/pages/AdminSubscriptionsPage/AdminSubscriptionDispatchDetailPage";
import { AdminSubscriptionsPage } from "./ui/pages/AdminSubscriptionsPage/AdminSubscriptionsPage";
import {
  AdminSurveyEditorPage,
  AdminSurveysPage,
} from "./ui/pages/AdminSurveysPage/AdminSurveysPage";
import { AdminTranslationsPage } from "./ui/pages/AdminTranslationsPage/AdminTranslationsPage";
import { AdminUsersPage } from "./ui/pages/AdminUsersPage/AdminUsersPage";
import { AirportCrowdPage } from "./ui/pages/AirportCrowdPage/AirportCrowdPage";
import { ArchiveDetailPage } from "./ui/pages/ArchiveDetailPage/ArchiveDetailPage";
import { ArchiveAreaPage } from "./ui/pages/ArchiveAreaPage/ArchiveAreaPage";
import { ArchiveAreaSpotPage } from "./ui/pages/ArchiveAreaPage/ArchiveAreaSpotPage";
import { ArchiveMetroDetailPage } from "./ui/pages/ArchiveMetroDetailPage/ArchiveMetroDetailPage";
import { ArchivePage } from "./ui/pages/ArchivePage/ArchivePage";
import { ArchiveSchoolDetailPage } from "./ui/pages/ArchiveSchoolDetailPage/ArchiveSchoolDetailPage";
import { ArticleDetailPage } from "./ui/pages/ArticleDetailPage/ArticleDetailPage";
import { ArticleListPage } from "./ui/pages/ArticleListPage/ArticleListPage";
import { AuthCallbackPage } from "./ui/pages/AuthCallbackPage/AuthCallbackPage";
import { BillingFailPage } from "./ui/pages/BillingPage/BillingFailPage";
import { BillingPage } from "./ui/pages/BillingPage/BillingPage";
import { MyGlowPassPage } from "./ui/pages/MyGlowPassPage/MyGlowPassPage";
import { BillingRenewalPage } from "./ui/pages/BillingPage/BillingRenewalPage";
import { BillingSuccessPage } from "./ui/pages/BillingPage/BillingSuccessPage";
import {
  CheckoutFailPage,
  CheckoutSuccessPage,
} from "./ui/pages/CheckoutResultPage/CheckoutResultPage";
import { DemoReceiptPage } from "./ui/pages/DemoReceiptPage/DemoReceiptPage";
import { EventDayPage } from "./ui/pages/EventDayPage/EventDayPage";
import { EventInfoDetailPage } from "./ui/pages/EventInfoPage/EventInfoDetailPage";
import { EventInfoPage } from "./ui/pages/EventInfoPage/EventInfoPage";
import { EventPublicDetailPage } from "./ui/pages/EventPublicDetailPage/EventPublicDetailPage";
import { EventsPage } from "./ui/pages/EventsPage/EventsPage";
import { ExchangeRatePage } from "./ui/pages/ExchangeRatePage/ExchangeRatePage";
import { GlowAlertsPage } from "./ui/pages/GlowAlertsPage/GlowAlertsPage";
import { GlowMapPage } from "./ui/pages/GlowMapPage/GlowMapPage";
import { GlowCommunityRedirect } from "./ui/pages/GlowPage/GlowCommunityRedirect";
import { GlowPage } from "./ui/pages/GlowPage/GlowPage";
import { GlowWeatherPage } from "./ui/pages/GlowWeatherPage/GlowWeatherPage";
import { HomePage } from "./ui/pages/HomePage/HomePage";
import { IntegratedSearchPage } from "./ui/pages/IntegratedSearchPage/IntegratedSearchPage";
import { MyArchivePage } from "./ui/pages/MyArchivePage/MyArchivePage";
import { MyPagePage } from "./ui/pages/MyPagePage/MyPagePage";
import { MyPaymentsPage } from "./ui/pages/MyPaymentsPage/MyPaymentsPage";
import { MyReservationsPage } from "./ui/pages/MyReservationsPage/MyReservationsPage";
import { MyReviewsPage } from "./ui/pages/MyReviewsPage/MyReviewsPage";
import { MySurveyPage } from "./ui/pages/MySurveyPage/MySurveyPage";
import { MyUserInfoPage } from "./ui/pages/MyUserInfoPage/MyUserInfoPage";
import { MyWishPage } from "./ui/pages/MyWishPage/MyWishPage";
import { NoticePublicDetailPage } from "./ui/pages/NoticePublicDetailPage/NoticePublicDetailPage";
import { NoticesPage } from "./ui/pages/NoticesPage/NoticesPage";
import { ProductPublicDetailPage } from "./ui/pages/ProductPublicDetailPage/ProductPublicDetailPage";
import { RecommendationMailUnsubscribePage } from "./ui/pages/RecommendationMailUnsubscribePage/RecommendationMailUnsubscribePage";
import { SubwayPage } from "./ui/pages/SubwayPage/SubwayPage";
import { RankingPage } from "./ui/pages/RankingPage/RankingPage";
import { WishPage } from "./ui/pages/WishPage/WishPage";

const AppRouter = DEMO_MODE ? HashRouter : BrowserRouter;

function App() {
  return (
    <AuthProvider>
      <I18nProvider>
        <AppRouter
          future={{
            v7_startTransition: true,
            v7_relativeSplatPath: true,
          }}
        >
          <Routes>
            <Route path="/auth/callback" element={<AuthCallbackPage />} />
            <Route path="/" element={<Layout />}>
              <Route index element={<HomePage />} />
              <Route path="wish" element={<WishPage />} />
              <Route path="glow" element={<GlowPage />} />
              <Route
                path="glow/community/:postId"
                element={<GlowCommunityRedirect />}
              />
              <Route path="event-day" element={<EventDayPage />} />
              <Route path="events" element={<EventsPage />} />
              <Route path="rankings" element={<RankingPage />} />
              <Route
                path="events/:documentId"
                element={<EventPublicDetailPage />}
              />
              <Route path="notices" element={<NoticesPage />} />
              <Route
                path="notices/:documentId"
                element={<NoticePublicDetailPage />}
              />
              <Route path="archive" element={<ArchivePage />} />
              <Route path="archive/metro/:placeId" element={<ArchiveMetroDetailPage />} />
              <Route path="archive/areas/:regionId" element={<ArchiveAreaPage />} />
              <Route path="archive/areas/:regionId/:areaId" element={<ArchiveAreaSpotPage />} />
              <Route
                path="archive/schools/:schoolId"
                element={<ArchiveSchoolDetailPage />}
              />
              <Route
                path="archive/:archiveId"
                element={<ArchiveDetailPage />}
              />
              <Route
                path="products/:id"
                element={<ProductPublicDetailPage />}
              />
              <Route path="articles" element={<ArticleListPage />} />
              <Route path="articles/:id" element={<ArticleDetailPage />} />
              <Route path="search" element={<IntegratedSearchPage />} />
              <Route
                path="recommendation-mail/unsubscribe"
                element={<RecommendationMailUnsubscribePage />}
              />
              <Route path="billing/renewal" element={<BillingRenewalPage />} />
              {DEMO_MODE ? (
                <Route path="demo-receipt" element={<DemoReceiptPage />} />
              ) : null}
              <Route element={<RequireAuth />}>
                <Route path="glow-alerts" element={<GlowAlertsPage />} />
                <Route path="mypage" element={<MyPagePage />} />
                <Route path="mypage/userInfo" element={<MyUserInfoPage />} />
                <Route path="my-survey" element={<MySurveyPage />} />
                <Route
                  path="user/glow-recommendation"
                  element={<AdminGlowRecommendationPage />}
                />
                <Route
                  path="admin/glow-recommendation"
                  element={<Navigate to="/user/glow-recommendation" replace />}
                />
                <Route
                  path="my-reservations"
                  element={<MyReservationsPage />}
                />
                <Route path="my-payments" element={<MyPaymentsPage />} />
                <Route
                  path="checkout/success"
                  element={<CheckoutSuccessPage />}
                />
                <Route path="checkout/fail" element={<CheckoutFailPage />} />
                <Route path="billing" element={<BillingPage />} />
                <Route path="my-glow-pass" element={<MyGlowPassPage />} />
                <Route
                  path="billing/success"
                  element={<BillingSuccessPage />}
                />
                <Route path="billing/fail" element={<BillingFailPage />} />
                <Route path="myreviewsfh" element={<MyReviewsPage />} />
                <Route path="my-archive" element={<MyArchivePage />} />
                <Route path="my-wish" element={<MyWishPage />} />
                <Route path="exchange-rate" element={<ExchangeRatePage />} />
                <Route path="subway" element={<SubwayPage />} />
                <Route path="event-info" element={<EventInfoPage />} />
                <Route
                  path="glow/event-info/:source/:contentId"
                  element={<EventInfoDetailPage standalone />}
                />
                <Route
                  path="event-info/:source/:contentId"
                  element={<EventInfoDetailPage />}
                />
                <Route path="airport-crowd" element={<AirportCrowdPage />} />
                <Route path="glow_map" element={<GlowMapPage />} />
                <Route path="glow-weather" element={<GlowWeatherPage />} />
              </Route>
              <Route element={<RequireAdmin />}>
                <Route path="admin/products" element={<AdminProductsPage />} />
                <Route
                  path="admin/products/new"
                  element={<AdminProductEditorPage />}
                />
                <Route
                  path="admin/products/:productId/edit"
                  element={<AdminProductEditorPage />}
                />
                <Route
                  path="admin/products/:productId"
                  element={<AdminProductRedirect />}
                />
                <Route path="admin/slots" element={<AdminSlotsPage />} />
                <Route path="admin/options" element={<AdminOptionsPage />} />
                <Route
                  path="admin/options/new"
                  element={<AdminOptionEditorPage />}
                />
                <Route
                  path="admin/options/:optionId/edit"
                  element={<AdminOptionEditorPage />}
                />
                <Route
                  path="admin/schedules"
                  element={<AdminSchedulesPage />}
                />
                <Route
                  path="admin/reservations"
                  element={<AdminReservationsPage />}
                />
                <Route path="admin/payments" element={<AdminPaymentsPage />} />
                <Route path="admin/billing" element={<AdminBillingPage />} />
                <Route path="admin/issues" element={<AdminIssuesPage />} />
                <Route
                  path="admin/issues/new"
                  element={<AdminIssueVolumeEditorPage />}
                />
                <Route
                  path="admin/issues/:issueSlug/edit"
                  element={<AdminIssueVolumeEditorPage />}
                />
                <Route
                  path="admin/issues/:issueSlug"
                  element={<AdminIssueArticlesPage />}
                />
                <Route
                  path="admin/issues/:issueSlug/articles/new"
                  element={<AdminIssueArticleEditorPage />}
                />
                <Route
                  path="admin/issues/:issueSlug/articles/:articleSlug/edit"
                  element={<AdminIssueArticleEditorPage />}
                />
                <Route
                  path="admin/issues/:issueSlug/articles/:articleSlug"
                  element={<AdminIssueArticlePage />}
                />
                <Route path="admin/banners" element={<AdminBannersPage />} />
                <Route path="admin/popups" element={<AdminPopupsPage />} />
                <Route path="admin/ads" element={<AdminAdsPage />} />
                <Route
                  path="admin/newsletters"
                  element={<AdminNewslettersPage />}
                />
                <Route path="admin/surveys" element={<AdminSurveysPage />} />
                <Route
                  path="admin/surveys/new"
                  element={<AdminSurveyEditorPage />}
                />
                <Route
                  path="admin/surveys/:surveyId/edit"
                  element={<AdminSurveyEditorPage />}
                />
                <Route path="admin/notices" element={<AdminNoticesPage />} />
                <Route
                  path="admin/notices/new"
                  element={<AdminNoticeEditorPage />}
                />
                <Route
                  path="admin/notices/:documentId/edit"
                  element={<AdminNoticeEditorPage />}
                />
                <Route
                  path="admin/notices/:documentId"
                  element={<AdminNoticeDetailPage />}
                />
                <Route path="admin/events" element={<AdminEventsPage />} />
                <Route
                  path="admin/events/new"
                  element={<AdminEventEditorPage />}
                />
                <Route
                  path="admin/events/:documentId"
                  element={<AdminEventDetailPage />}
                />
                <Route
                  path="admin/events/:documentId/edit"
                  element={<AdminEventEditorPage />}
                />
                <Route
                  path="admin/subscriptions"
                  element={<AdminSubscriptionsPage />}
                />
                <Route
                  path="admin/subscriptions/dispatches/:dispatchId"
                  element={<AdminSubscriptionDispatchDetailPage />}
                />
                <Route
                  path="admin/subscriptions/mail-logs/:mailLogId"
                  element={<AdminMailLogDetailPage />}
                />
                <Route path="admin/users" element={<AdminUsersPage />} />
                <Route
                  path="admin/auth-verifications"
                  element={<AdminAuthVerificationPage />}
                />
                <Route path="admin/reviews" element={<AdminReviewsPage />} />
                <Route
                  path="admin/glow-community/reports"
                  element={<AdminGlowCommunityReportsPage />}
                />
                <Route
                  path="admin/translations"
                  element={<AdminTranslationsPage />}
                />
                <Route path="admin/partners" element={<AdminPartnersPage />} />
                <Route path="admin/archive-schools" element={<AdminArchiveSchoolsPage />} />
                <Route path="admin/archive-dead-letters" element={<AdminArchiveDeadLettersPage />} />
                <Route path="admin/archive-search" element={<AdminArchiveSearchPage />} />
                <Route
                  path="admin/lucky-draws"
                  element={<AdminLuckyDrawsPage />}
                />
                <Route
                  path="admin/event-meta/dead-letters"
                  element={<AdminEventMetaDeadLettersPage />}
                />
                <Route
                  path="admin/event-external-ids"
                  element={<AdminEventExternalIdsPage />}
                />
                <Route
                  path="admin/event-search"
                  element={<AdminEventSearchPage />}
                />
                <Route
                  path="admin/server-status"
                  element={<AdminServerStatusPage />}
                />
                <Route
                  path="admin/newsletters/new"
                  element={<AdminNewsletterEditorPage />}
                />
                <Route
                  path="admin/newsletters/:newsletterSlug/edit"
                  element={<AdminNewsletterEditorPage />}
                />
                <Route
                  path="admin/newsletters/:newsletterSlug"
                  element={<AdminNewsletterDetailPage />}
                />
                {ROUTED_TOOL_ITEMS.map((item) => (
                  <Route
                    key={item.href}
                    path={item.href.slice(1)}
                    element={<AdminBackendToolsPage menuItem={item} />}
                  />
                ))}
              </Route>
              <Route element={<RequireOpsStaff />}>
                <Route
                  path="admin/ops-changes"
                  element={<AdminOpsChangesPage />}
                />
                <Route
                  path="admin/wish-categories"
                  element={<AdminWishCategoriesPage />}
                />
                <Route
                  path="admin/product-qnas"
                  element={<AdminProductQnasPage />}
                />
              </Route>
              <Route path="*" element={<HomePage />} />
            </Route>
          </Routes>
        </AppRouter>
      </I18nProvider>
    </AuthProvider>
  );
}

export default App;
