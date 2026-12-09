/** Route table. Layouts are parent routes, so they stay mounted across child navigations. */
export const routes = [
  { path: '/', redirect: '/home' },
  {
    path: '/',
    component: () => import('@/layouts/AuthLayout.vue'),
    children: [
      {
        path: 'login',
        name: 'Login',
        component: () => import('@/features/auth/pages/LoginPage.vue'),
        meta: { guest: true },
      },
      {
        path: 'register',
        name: 'Register',
        component: () => import('@/features/auth/pages/RegisterPage.vue'),
        meta: { guest: true },
      },
      {
        path: 'forgot-password',
        name: 'ForgotPassword',
        component: () => import('@/features/auth/pages/ForgotPasswordPage.vue'),
        meta: { guest: true },
      },
      {
        path: 'reset-password',
        name: 'ResetPassword',
        component: () => import('@/features/auth/pages/ResetPasswordPage.vue'),
        meta: { guest: true },
      },
      {
        path: 'resend-verification',
        name: 'ResendVerification',
        component: () => import('@/features/auth/pages/ResendVerificationPage.vue'),
        meta: { guest: true },
      },
      {
        path: 'verify-email',
        name: 'VerifyEmail',
        component: () => import('@/features/auth/pages/VerifyEmailPage.vue'),
      },
      {
        path: 'auth/callback',
        name: 'AuthCallback',
        component: () => import('@/features/auth/pages/AuthCallbackPage.vue'),
      },
    ],
  },
  {
    path: '/',
    component: () => import('@/layouts/DefaultLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      {
        path: 'home',
        name: 'Home',
        component: () => import('@/features/threads/pages/HomePage.vue'),
      },
      {
        path: 'threads',
        name: 'ThreadList',
        component: () => import('@/features/threads/pages/ThreadListPage.vue'),
      },
      {
        path: 'thread/:id',
        name: 'ThreadDetail',
        component: () => import('@/features/threads/pages/ThreadDetailPage.vue'),
      },
      {
        path: 'users/:id',
        name: 'UserProfile',
        component: () => import('@/features/users/pages/UserProfilePage.vue'),
      },
      {
        path: 'following',
        name: 'Following',
        component: () => import('@/features/follows/pages/FollowingPage.vue'),
      },
      {
        path: 'search',
        name: 'Search',
        component: () => import('@/features/search/pages/SearchPage.vue'),
      },
      {
        path: 'settings',
        component: () => import('@/layouts/SettingsLayout.vue'),
        redirect: '/settings/profile',
        children: [
          {
            path: 'profile',
            name: 'SettingsProfile',
            component: () => import('@/features/settings/pages/ProfilePage.vue'),
          },
          {
            path: 'password',
            name: 'SettingsPassword',
            component: () => import('@/features/settings/pages/PasswordPage.vue'),
          },
          {
            path: 'preferences',
            name: 'SettingsPreferences',
            component: () => import('@/features/settings/pages/PreferencesPage.vue'),
          },
        ],
      },
      {
        path: 'admin',
        component: () => import('@/layouts/AdminLayout.vue'),
        meta: { requiresStaff: true },
        children: [
          {
            path: '',
            name: 'AdminDashboard',
            component: () => import('@/features/admin/pages/DashboardPage.vue'),
          },
          {
            path: 'moderation',
            name: 'AdminModeration',
            component: () => import('@/features/admin/pages/ModerationPage.vue'),
          },
          {
            path: 'topics',
            name: 'AdminTopics',
            component: () => import('@/features/admin/pages/TopicsPage.vue'),
          },
          {
            path: 'users',
            name: 'AdminUsers',
            component: () => import('@/features/admin/pages/UsersPage.vue'),
            meta: { requiresAdmin: true },
          },
        ],
      },
    ],
  },
  {
    path: '/error/:statusCode(403|404|500)',
    name: 'ErrorPage',
    component: () => import('@/app/pages/ErrorPage.vue'),
  },
  { path: '/:pathMatch(.*)*', redirect: '/error/404' },
]
