# KLE Tech email booking priority

## Business rule

Signup assigns **Student** to an email at the exact `kletech.ac.in` domain and **Others** to any other valid email. The backend matches the domain case-insensitively and ignores any unprivileged role supplied by the signup client. A Student can make Student or Others bookings. An Others account can make Others bookings. A database migration applies the same rule to existing Student and Others accounts. Faculty and administrator assignments retain their existing review and access rules. A faculty account awaiting approval or losing faculty access uses the same domain-based rule for its standard permissions.

An active account with a verified email at the exact `kletech.ac.in` domain receives **one additional priority point** for new `OTHERS` bookings. The backend checks the normalized address saved on the account. Unverified addresses, subdomains, and lookalike domains receive the standard weight.

| Request category | Default weight | Weight with a verified KLE Tech email |
| --- | ---: | ---: |
| Others | 5 | 6 |
| Student | 10 | 10 |
| Faculty/Staff | 20 | 20 |
| Institutional Event | 30 | 30 |

The optimizer maximizes the total weight of a conflict-free plan. When two eligible Others requests compete for the same free slot, the verified KLE Tech request takes precedence over an otherwise equivalent standard request. Direct booking confirms a free slot immediately. An occupied slot still follows the existing conflict and role-based override policy. Confirmed bookings retain the weight and policy reference recorded at creation, including after a reschedule.

## User workflow

1. Sign up with a `@kletech.ac.in` address to receive the Student role, then sign in. Existing KLE Tech accounts can also verify their email. External email addresses remain valid for signup and receive the Others role.
2. Open **Profile & settings**, then select **Send verification email** under **Booking priority**.
3. Open the email link within 15 minutes and select **Verify email**. Profile displays the verified priority status, and the benefit applies to future eligible requests without a new sign-in.

Only the signed-in account can request a link, and it can request another link after one minute. The confirmation link may be opened in a separate browser. The existing verification transaction checks the active account, expiry, and original email address, consumes the token once, and stores the verification flag. The database stores the token hash. Changing the registered address clears its verified status.

## Code changes

| Area | Changes |
| --- | --- |
| Signup and permissions | `AuthService` classifies new accounts using `User.roleForEmail`, and registration audit records capture the assigned role. `Role` and `PriorityPolicy` give Others accounts access to the Others booking category. `FacultyAccessService` uses the email-based role when revoking faculty access. |
| Verification API | `EmailVerificationController` exposes authenticated `GET /api/v1/email-verification` for status and `POST /api/v1/email-verification/request` for delivery. Public `POST /api/v1/auth/verify-email` accepts the token in the request body. `SecurityConfig` permits the confirmation endpoint, and `ErrorCode` provides a mail delivery error for the UI. |
| Eligibility and token handling | `User` checks the exact KLE Tech domain and verification status. `EmailVerificationService` and `EmailVerificationTokenRepository` enforce account eligibility and the resend interval. `VerificationEmailSender` puts the token in the link fragment so the browser sends it to the server only during confirmation. |
| Booking and scheduling | `SchedulingRequest` carries the server-derived eligibility flag. `BookingWorkflowService` reads the account during booking creation. `PriorityPolicy` computes the effective weight and appends `:KLETECH_EMAIL` to the persisted policy reference when it applies. `AllocationDecider` uses the effective weight consistently for allocations and authorized override comparisons. `SchedulingProperties` validates that the Others weight leaves room for the extra point. |
| Batch and alternatives API | `SchedulingApiService` supplies the signed-in user's eligibility for alternatives. Admin batch items can name an existing account with `requesterId`. The API reads its effective role and verified status from the database. Role-only items continue to use their category weight. `OptimizeItem` accepts and validates the optional ID, and `SchedulingService` reports the effective weights it passes to the optimizer. |
| Frontend | `AuthPage.tsx` uses `you@kletech.ac.in` as the email placeholder. `types/index.ts` and `utils/domain.ts` support the Others role and its booking category. `AuthContext.tsx` refreshes the saved session role through `GET /api/v1/auth/me` on load and when the tab regains focus. `Profile.tsx` displays email verification status and requests a link. `VerifyEmail.tsx` confirms the token and refreshes the cached status. `authApi.ts` and `main.tsx` connect the API and route. |
| Configuration and storage | `application.yml` defines common SMTP settings and the verification URL. `application-dev.yml` provides the development SMTP host default. Flyway migration `V10__allow_others_user_role.sql` extends the users role constraint to accept `OTHERS`. Migration `V11__classify_standard_users_by_email.sql` corrects previously saved Student and Others roles. Email verification reuses the existing token schema. |

## SMTP setup

Before starting Spring Boot, set `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, and `MAIL_PASSWORD` for the mail provider. Set `MAIL_FROM` if the sender address differs from the SMTP username. Set `EMAIL_VERIFICATION_URL` to the frontend's reachable `/verify-email` URL when recipients open the message away from the local machine. The local default is `http://localhost:3000/verify-email`. Supply credentials outside version control.

## Verification

- The backend integration tests check Student signup, Others signup, and Others booking permissions. The email-priority integration tests cover the standard weight before verification, the boosted weight and policy reference afterward, token replay, the resend interval, lookalike domains, and a competing batch allocation.
- The frontend production build and all 13 frontend tests passed.
- The integration tests use a mocked mail sender. Real email delivery requires SMTP credentials, which are missing from the current local environment.
