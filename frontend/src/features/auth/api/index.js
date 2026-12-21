import { post } from "../../../shared/http/client.js";

/** Sign-in, registration and the password/verification emails. */
export const authApi = {
  login: (body) => post("/auth/login", body),
  /** Second step for an account with an authenticator: the challenge from login plus the code. */
  loginWithTwoFactor: (challengeToken, code) =>
    post("/auth/login/2fa", { challengeToken, code }),
  register: (body) => post("/auth/register", body),
  verify: (body) => post("/auth/verify", body),
  resend: (identifier) =>
    post("/auth/resend-verification", { identifier }),
  forgot: (identifier) =>
    post("/auth/forgot-password", { identifier }),
  reset: (body) => post("/auth/reset-password", body),
  logout: () => post("/auth/logout"),
  /** A staff account asks the owner for access from the sign-in page. */
  requestAdmin: (body) => post("/auth/admin-request", body),
};

authApi.resendVerification = authApi.resend;
authApi.forgotPassword = authApi.forgot;
authApi.resetPassword = authApi.reset;
