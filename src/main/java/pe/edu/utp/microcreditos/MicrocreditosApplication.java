package pe.edu.utp.microcreditos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // Habilita la ejecución de procesos asíncronos programados
public class MicrocreditosApplication {

	public static void main(String[] args) {
		SpringApplication.run(MicrocreditosApplication.class, args);
	}
}