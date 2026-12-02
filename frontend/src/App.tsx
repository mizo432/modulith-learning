import React, {useEffect, useState} from 'react';
import {BrowserRouter as Router, Navigate, Route, Routes} from 'react-router-dom';
import {Box, Container, CssBaseline} from '@mui/material';
import Header from './components/Header';
import NotificationSnackbar from './components/NotificationSnackbar';
import Dashboard from './pages/Dashboard';
import Login from './pages/Login';
import ChangePassword from './pages/ChangePassword';
import NotFound from './pages/NotFound';
import UserList from './pages/users/UserList';
import UserCreate from './pages/users/UserCreate';
import UserEdit from './pages/users/UserEdit';
import ProductSelection from './pages/ProductSelection';
import ProductList from './pages/products/ProductList';
import ProductCreate from './pages/products/ProductCreate';
import ProductEdit from './pages/products/ProductEdit';
import ProjectList from './pages/projects/ProjectList';
import ProjectDetail from './pages/projects/ProjectDetail';
import ProjectCreate from './pages/projects/ProjectCreate';
import ProjectEdit from './pages/projects/ProjectEdit';
import ScrumTeamList from './pages/products/ScrumTeamList';
import ScrumTeamCreate from './pages/products/ScrumTeamCreate';
import ScrumTeamEdit from './pages/products/ScrumTeamEdit';
import SprintList from './pages/products/SprintList';
import SprintSettings from './pages/products/SprintSettings';
import BacklogItemList from './pages/products/BacklogItemList';
import BacklogItemDetail from './pages/products/BacklogItemDetail';
import FeatureList from './pages/products/FeatureList';
import FeatureDetail from './pages/products/FeatureDetail';
import StoryMapBoard from './pages/products/StoryMapBoard';
import FeatureDashboard from './pages/products/FeatureDashboard';
import PersonaList from './pages/products/PersonaList';
import JobLaunchPage from './pages/JobLaunchPage';
import {AuthProvider, useAuth} from './contexts/AuthContext';
import {ToastProvider} from './contexts/ToastContext';

// Protected route component that redirects to login if not authenticated
const ProtectedRoute = ({children}: { children: React.ReactNode }) => {
  const {isAuthenticated, isFirstLogin} = useAuth();

  if (!isAuthenticated) {
    return <Navigate to="/login"/>;
  }

  // If user needs to change password on first login, redirect to change-password
  if (isFirstLogin) {
    return <Navigate to="/change-password"/>;
  }

  return <>{children}</>;
};

// First login route - redirects to change-password if first login, otherwise to dashboard
const FirstLoginRoute = ({children}: { children: React.ReactNode }) => {
  const {isAuthenticated, isFirstLogin} = useAuth();

  if (!isAuthenticated) {
    return <Navigate to="/login"/>;
  }

  if (!isFirstLogin) {
    return <Navigate to="/"/>;
  }

  return <>{children}</>;
};

// Admin route component that redirects to dashboard if not admin
const AdminRoute = ({children}: { children: React.ReactNode }) => {
  const {isAuthenticated, isAdmin} = useAuth();

  if (!isAuthenticated) {
    return <Navigate to="/login"/>;
  }

  if (!isAdmin) {
    return <Navigate to="/"/>;
  }

  return <>{children}</>;
};

// App content component (inside Router)
const AppContent = () => {
  const [isLoading, setIsLoading] = useState(true);
  const {employeeId} = useAuth();

  useEffect(() => {
    // Check authentication status when the app loads
    const checkAuth = async () => {
      // You could make an API call here to validate the token if needed
      setIsLoading(false);
    };

    checkAuth();
  }, []);

  if (isLoading) {
    return <div>Loading...</div>;
  }

  return (
      <>
        <CssBaseline/>
        <Box sx={{display: 'flex', flexDirection: 'column', minHeight: '100vh'}}>
          <Header/>
          <Container component="main" sx={{flexGrow: 1, py: 4}}>
            <Routes>
              <Route path="/login" element={<Login/>}/>
              <Route path="/change-password" element={
                                                <FirstLoginRoute>
                                                 <ChangePassword/>
                                               </FirstLoginRoute>
                                             }/>
              <Route path="/" element={
                                 <ProtectedRoute>
                                  <Dashboard/>
                                </ProtectedRoute>
                              }/>
              {/* Product management routes */}
              <Route path="/products" element={
                                         <ProtectedRoute>
                                          <ProductSelection/>
                                        </ProtectedRoute>
                                      }/>
              <Route path="/products/all" element={
                                          <ProtectedRoute>
                                           <ProductList/>
                                         </ProtectedRoute>
                                       }/>
              <Route path="/products/add" element={
                                           <ProtectedRoute>
                                            <ProductCreate/>
                                          </ProtectedRoute>
                                        }/>
              <Route path="/products/edit/:id" element={
                                                 <ProtectedRoute>
                                                  <ProductEdit/>
                                                </ProtectedRoute>
                                              }/>
              {/* User management routes - admin only */}
              <Route path="/users/all" element={
                                          <AdminRoute>
                                           <UserList/>
                                         </AdminRoute>
                                       }/>
              <Route path="/users/add" element={
                                          <AdminRoute>
                                           <UserCreate/>
                                         </AdminRoute>
                                       }/>
              <Route path="/users/edit/:id" element={
                                               <AdminRoute>
                                                <UserEdit/>
                                              </AdminRoute>
                                            }/>
              {/* Project management routes */}
              <Route path="/projects" element={
                                         <ProtectedRoute>
                                          <ProjectList/>
                                        </ProtectedRoute>
                                      }/>
              <Route path="/projects/create" element={
                                                <ProtectedRoute>
                                                 <ProjectCreate/>
                                               </ProtectedRoute>
                                             }/>
              <Route path="/projects/edit/:id" element={
                                                  <ProtectedRoute>
                                                   <ProjectEdit/>
                                                 </ProtectedRoute>
                                               }/>
              <Route path="/projects/:id" element={
                                             <ProtectedRoute>
                                              <ProjectDetail/>
                                            </ProtectedRoute>
                                          }/>
              {/* Scrum Team management routes */}
              <Route path="/products/:productId/scrum-teams" element={
                                                        <ProtectedRoute>
                                                         <ScrumTeamList/>
                                                       </ProtectedRoute>
                                                     }/>
              <Route path="/products/:productId/scrum-teams/create" element={
                                                                    <ProtectedRoute>
                                                                     <ScrumTeamCreate/>
                                                                   </ProtectedRoute>
                                                                 }/>
              <Route path="/products/:productId/scrum-teams/edit/:scrumTeamId" element={
                                                                                   <ProtectedRoute>
                                                                                    <ScrumTeamEdit/>
                                                                                  </ProtectedRoute>
                                                                                }/>
              <Route path="/products/:productId/scrum-teams/edit/:scrumTeamId/sprints" element={
                                                                                          <ProtectedRoute>
                                                                                           <SprintList/>
                                                                                         </ProtectedRoute>
                                                                                       }/>
              <Route path="/products/:productId/sprint-settings" element={
                                                                        <ProtectedRoute>
                                                                         <SprintSettings/>
                                                                       </ProtectedRoute>
                                                                     }/>
              {/* Backlog Item management routes */}
              <Route path="/products/:productId/scrum-teams/:scrumTeamId/backlog-items" element={
                                                                                          <ProtectedRoute>
                                                                                           <BacklogItemList/>
                                                                                         </ProtectedRoute>
                                                                                       }/>
              <Route path="/products/:productId/scrum-teams/:scrumTeamId/backlog-items/:backlogItemId" element={
                                                                                          <ProtectedRoute>
                                                                                           <BacklogItemDetail/>
                                                                                         </ProtectedRoute>
                                                                                       }/>
              {/* Feature management routes */}
              <Route path="/products/:productId/scrum-teams/:scrumTeamId/features" element={
                                                                                          <ProtectedRoute>
                                                                                           <FeatureList/>
                                                                                         </ProtectedRoute>
                                                                                       }/>
              <Route path="/products/:productId/scrum-teams/:scrumTeamId/features/:featureId" element={
                                                                                          <ProtectedRoute>
                                                                                           <FeatureDetail/>
                                                                                         </ProtectedRoute>
                                                                                       }/>
              <Route path="/products/:productId/scrum-teams/:scrumTeamId/feature-dashboard" element={
                                                                                          <ProtectedRoute>
                                                                                           <FeatureDashboard/>
                                                                                         </ProtectedRoute>
                                                                                       }/>
              {/* Story Map routes */}
              <Route path="/products/:productId/scrum-teams/:scrumTeamId/story-maps" element={
                                                                                          <ProtectedRoute>
                                                                                           <StoryMapBoard/>
                                                                                         </ProtectedRoute>
                                                                                       }/>
              {/* Persona management routes */}
              <Route path="/personas" element={
                                         <ProtectedRoute>
                                          <PersonaList/>
                                        </ProtectedRoute>
                                      }/>
              {/* Job manual launch route - admin only */}
              <Route path="/jobs/launch" element={
                                          <AdminRoute>
                                           <JobLaunchPage/>
                                         </AdminRoute>
                                       }/>
              <Route path="*" element={<NotFound/>}/>
            </Routes>
          </Container>
          {/* 通知スナックバー（全画面で表示） */}
          {employeeId && <NotificationSnackbar employeeId={employeeId}/>}
        </Box>
      </>
  );
};

function App() {
  return (
      <Router>
        <AuthProvider>
          <ToastProvider>
            <AppContent/>
          </ToastProvider>
        </AuthProvider>
      </Router>
  );
}

export default App; 