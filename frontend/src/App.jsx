import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { useAuth } from "./auth-context";
import ProtectedRoute from "./components/ProtectedRoute";
import Login from "./pages/Login";
import Register from "./pages/Register";
import Dashboard from "./pages/Dashboard";
import ForgotPassword from "./pages/ForgotPassword";
import ResetPassword from "./pages/ResetPassword";
import UserProfile from "./pages/UserProfile";
import Events from "./pages/Events";
import StudentRegistrations from "./pages/StudentRegistrations";
import OrganizerEventAttendance from "./pages/OrganizerEventAttendance";
import StudentParticipation from "./pages/StudentParticipation";
import AdminParticipationReport from "./pages/AdminParticipationReport";
import NotFound from "./pages/NotFound";

const AttendanceScanner = lazy(() => import("./pages/AttendanceScanner"));

function Home() {
  const { user, loading } = useAuth();
  if (loading) return <p>Loading...</p>;
  return <Navigate to={user ? user.dashboardPath : "/login"} replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Home />} />
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />
      <Route path="/forgot-password" element={<ForgotPassword />} />
      <Route path="/reset-password" element={<ResetPassword />} />
      <Route path="/profile" element={
        <ProtectedRoute>
          <UserProfile />
        </ProtectedRoute>
      } />
      <Route path="/events" element={
        <ProtectedRoute>
          <Events view="browse" />
        </ProtectedRoute>
      } />
      <Route path="/organizer/events" element={
        <ProtectedRoute roles={["ORGANIZER"]}>
          <Events view="my" />
        </ProtectedRoute>
      } />
      <Route path="/organizer/events/:eventId/attendance" element={
        <ProtectedRoute roles={["ORGANIZER"]}>
          <OrganizerEventAttendance />
        </ProtectedRoute>
      } />
      <Route path="/organizer/events/new" element={
        <ProtectedRoute roles={["ORGANIZER"]}>
          <Events view="create" />
        </ProtectedRoute>
      } />
      <Route path="/organizer/attendance" element={
        <ProtectedRoute roles={["ORGANIZER"]}>
          <Suspense fallback={<p>Loading attendance scanner...</p>}>
            <AttendanceScanner />
          </Suspense>
        </ProtectedRoute>
      } />
      <Route path="/admin/events/manage" element={
        <ProtectedRoute roles={["ADMINISTRATOR"]}>
          <Events view="manage" />
        </ProtectedRoute>
      } />
      <Route path="/student/registrations" element={
        <ProtectedRoute roles={["STUDENT"]}>
          <StudentRegistrations />
        </ProtectedRoute>
      } />
      <Route path="/student/participation" element={
        <ProtectedRoute roles={["STUDENT"]}>
          <StudentParticipation />
        </ProtectedRoute>
      } />
      <Route path="/admin/reports/participation" element={
        <ProtectedRoute roles={["ADMINISTRATOR"]}>
          <AdminParticipationReport />
        </ProtectedRoute>
      } />

      <Route path="/student/dashboard" element={
        <ProtectedRoute roles={["STUDENT"]}>
          <Dashboard />
        </ProtectedRoute>
      } />
      <Route path="/organizer/dashboard" element={
        <ProtectedRoute roles={["ORGANIZER"]}>
          <Dashboard />
        </ProtectedRoute>
      } />
      <Route path="/admin/dashboard" element={
        <ProtectedRoute roles={["ADMINISTRATOR"]}>
          <Dashboard />
        </ProtectedRoute>
      } />

      <Route path="*" element={<NotFound />} />
    </Routes>
  );
}