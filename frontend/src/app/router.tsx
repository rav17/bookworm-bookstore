import { createBrowserRouter, type RouteObject } from "react-router";
import { AppShell } from "./AppShell";
import { NotFoundPage, RootErrorPage, RouteErrorPage, RouteLoading } from "./RouteStates";

// Route views use lazy entry points; feature data stays in TanStack Query, not route loaders.
export const appRoutes: RouteObject[] = [
  {
    path: "/",
    Component: AppShell,
    ErrorBoundary: RootErrorPage,
    HydrateFallback: RouteLoading,
    children: [
      {
        ErrorBoundary: RouteErrorPage,
        children: [
          {
            index: true,
            lazy: async () => ({ Component: (await import("../features/catalog")).HomePage }),
          },
          {
            path: "books",
            lazy: async () => ({ Component: (await import("../features/catalog")).CatalogPage }),
          },
          {
            path: "recommendations",
            lazy: async () => ({ Component: (await import("../features/catalog")).RecommendationsPage }),
          },
          {
            path: "books/:bookId",
            lazy: async () => ({ Component: (await import("../features/product")).ProductDetailPage }),
          },
          {
            path: "register",
            lazy: async () => ({ Component: (await import("../features/auth")).RegisterPage }),
          },
          {
            path: "sign-in",
            lazy: async () => ({ Component: (await import("../features/auth")).SignInPage }),
          },
          {
            path: "cart",
            lazy: async () => ({ Component: (await import("../features/cart/pages")).CartPage }),
          },
          {
            path: "addresses",
            lazy: async () => ({ Component: (await import("../features/cart/pages")).AddressBook }),
          },
          {
            path: "checkout",
            lazy: async () => ({ Component: (await import("../features/cart/pages")).CheckoutQuote }),
          },
          {
            path: "orders",
            lazy: async () => ({ Component: (await import("../features/orders/OrderHistoryPage")).OrderHistoryPage }),
          },
          {
            path: "orders/:orderId",
            lazy: async () => ({ Component: (await import("../features/orders/OrderDetailPage")).OrderDetailPage }),
          },
          {
            path: "orders/:orderId/payment",
            lazy: async () => ({ Component: (await import("../features/payment/PaymentPage")).PaymentPage }),
          },
          {
            path: "orders/:orderId/confirmation",
            lazy: async () => ({ Component: (await import("../features/orders/OrderConfirmation")).OrderConfirmation }),
          },
          { path: "*", Component: NotFoundPage },
        ],
      },
    ],
  },
];

export function createAppRouter() {
  return createBrowserRouter(appRoutes);
}
