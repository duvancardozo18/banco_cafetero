package co.bancocafetero.transferencias.application.fakes;

public interface ConInstantanea {

    Object instantanea();

    void restaurar(Object instantanea);
}
