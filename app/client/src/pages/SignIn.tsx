import {
  Button,
  Paper,
  TextField
} from "@mui/material";
import React, {useEffect, useState} from "react";
import {useFormik} from "formik";
import * as yup from "yup";
import { useTranslation } from 'react-i18next';

import {setDocTitle} from "../common/docUtils";
import {AuthControllerApiFactory} from "../api";
import {useSearchParams} from "react-router-dom";
import {useSnackbar} from "notistack";

export default function SignIn() {
  const { t } = useTranslation('auth');
  setDocTitle(t('signIn'));
  const [isUserSet, setIsUserSet] = useState(true);
  const {enqueueSnackbar} = useSnackbar();
  const api = AuthControllerApiFactory();
  const [params] = useSearchParams();
  const from = params.get("from");
  const isMcpLogin = from?.startsWith("/oauth/authorize?") || from?.startsWith("/oauth/consent?");
  const isReaderApproval = from?.startsWith("/ai/approve?");

  useEffect(() => {
    api.isUserSetUsingGET().then(res => {
      setIsUserSet(res.data.data);
    });
  }, []);


  const formikLogin = useFormik({
    enableReinitialize: true,
    initialValues: {
      username: '',
      password: ''
    },
    validationSchema: yup.object({
      username: yup.string().required(t('usernameRequired')),
      password: yup.string().required(t('passwordRequired')),
    }),
    onSubmit: async (values) => {
      let canLogin = true;
      if (!isUserSet) {
        canLogin = false;
        const signupRes = await api.signupUsingPOST(values);
        if (signupRes.data.code === 0) {
          canLogin = true;
          setIsUserSet(true);
          enqueueSnackbar(t('createUserSuccess'), {
            variant: "success",
            anchorOrigin: {vertical: "bottom", horizontal: "center"}
          });
        }
      }
      if (canLogin) {
        api.signinUsingPOST(values).then((loginRes) => {
          if (loginRes.data.code === 0) {
            if(from!=null){
              window.location.href = from;
            }
            else {
              window.location.href = '/';
            }
          }
        }).catch((err)=>{
          enqueueSnackbar(t('loginFailed', { error: err }), {
            variant: "error",
            anchorOrigin: {vertical: "bottom", horizontal: "center"}
          });
        })
      }
    }
  })

  return <div className={'flex items-center justify-center min-h-full h-auto py-6 sm:py-0 sm:h-full bg-[#fafafa] px-4 sm:px-0'}>
    <Paper className={'w-full max-w-[530px] flex justify-center mx-auto'} elevation={4}>
      <div className={'w-full px-6 sm:px-0 sm:w-9/12'}>
        <form onSubmit={formikLogin.handleSubmit} className={''}>
          <div className="mt-6 sm:mt-8 flex justify-center">
            <img src="/android-chrome-192x192.png" alt="Huntly" className="h-[50px] w-[50px]" />
          </div>
          <div className={'flex justify-center'}>
            <h1 className="text-xl sm:text-2xl">{t('signIn')}</h1>
          </div>

          {isUserSet && (isMcpLogin || isReaderApproval) && (
            <p className="text-sm text-slate-600 mb-3">{t(isReaderApproval ? 'readerSignIn' : 'mcpSignIn')}</p>
          )}
          <div>
            <TextField
              autoFocus
              margin="dense"
              id="username"
              label={t('username')}
              value={formikLogin.values.username}
              onChange={formikLogin.handleChange}
              error={formikLogin.touched.username && Boolean(formikLogin.errors.username)}
              helperText={formikLogin.touched.username && formikLogin.errors.username}
              type="text"
              fullWidth
              variant="outlined"
              size="medium"
            />
          </div>
          <div className={'mt-2'}>
            <TextField
              margin="dense"
              id="password"
              label={t('password')}
              value={formikLogin.values.password}
              onChange={formikLogin.handleChange}
              error={formikLogin.touched.password && Boolean(formikLogin.errors.password)}
              helperText={formikLogin.touched.password && formikLogin.errors.password}
              type="password"
              fullWidth={true}
              variant="outlined"
              size="medium"
            />
          </div>
          <div className={'mt-6 sm:mt-8'}>
            {isUserSet &&
                <Button
                    type="submit"
                    color="primary"
                    variant="contained"
                    fullWidth={true}
                    size="large"
                    sx={{ py: { xs: 1.5, sm: 1 } }}
                >
                    {t('signInButton')}
                </Button>
            }
            {
              !isUserSet && <Button
                    type="submit"
                    color="secondary"
                    variant="contained"
                    fullWidth={true}
                    size="large"
                    sx={{ py: { xs: 1.5, sm: 1 } }}
                >
                    {t('createAdminUser')}
                </Button>
            }
          </div>
        </form>

        <footer className="text-center mt-12 sm:mt-20 mb-6 text-gray-400 text-sm sm:text-base">
          Copyright © <a href="https://twitter.com/lcomplete_wild" target="_blank" rel="noreferrer"
                         className="text-sky-600 hover:underline">lcomplete</a> 2023
        </footer>
      </div>
    </Paper>
  </div>
}
