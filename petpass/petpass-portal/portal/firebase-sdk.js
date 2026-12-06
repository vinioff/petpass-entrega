/*
 * Carrega o SDK do Firebase (só Auth) direto da CDN oficial e o expõe em window.PetPassFirebase.
 * A versão abaixo é a do SDK; para atualizar, troque o número (o console do Firebase mostra a versão atual
 * no trecho de código que ele gera ao registrar o app Web).
 */
import { initializeApp } from "https://www.gstatic.com/firebasejs/10.8.0/firebase-app.js";
import {
  getAuth, signInWithEmailAndPassword, createUserWithEmailAndPassword,
  deleteUser, signOut, onAuthStateChanged, sendPasswordResetEmail
} from "https://www.gstatic.com/firebasejs/10.8.0/firebase-auth.js";

window.PetPassFirebase = {
  initializeApp, getAuth, signInWithEmailAndPassword, createUserWithEmailAndPassword,
  deleteUser, signOut, onAuthStateChanged, sendPasswordResetEmail
};
window.dispatchEvent(new Event("petpass:firebase"));
