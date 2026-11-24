pipeline {
    agent any

    environment {
        // Cấu hình vùng & tài nguyên AWS
        AWS_REGION    = 'ap-southeast-1'
        ECR_REPO      = 'rentops-backend'
        ECS_CLUSTER   = 'rentops-cluster'
        ECS_SERVICE   = 'rentops-backend-service'
        DESIRED_COUNT = '2'

        // SonarQube URL (Jenkins chạy trực tiếp trên EC2 host kết nối tới SonarQube container qua port 9000)
        SONAR_URL     = 'http://localhost:9000'

        // Java 22 Environment (Khớp với <java.version>22</java.version> trong pom.xml)
        JAVA_HOME     = '/usr/lib/jvm/java-22-openjdk-amd64'
        PATH          = "/usr/lib/jvm/java-22-openjdk-amd64/bin:${env.PATH}"
    }

    options {
        timeout(time: 45, unit: 'MINUTES') 
        buildDiscarder(logRotator(numToKeepStr: '10'))
        disableConcurrentBuilds()
        skipDefaultCheckout(true) // Tránh checkout trùng lặp 2 lần với Stage Checkout SCM
    }

    stages {
        stage('Initialize & Resolve AWS Identity') {
            steps {
                echo '=== Bước 1: Khởi tạo & Lấy động AWS Account ID qua IAM Instance Profile ==='
                script {
                    env.AWS_ACCOUNT_ID = sh(
                        script: 'aws sts get-caller-identity --query Account --output text --no-cli-pager',
                        returnStdout: true
                    ).trim()

                    env.ECR_REGISTRY = "${env.AWS_ACCOUNT_ID}.dkr.ecr.${env.AWS_REGION}.amazonaws.com"
                    env.IMAGE_URI    = "${env.ECR_REGISTRY}/${env.ECR_REPO}"

                    echo "AWS Account ID nhận diện: ${env.AWS_ACCOUNT_ID}"
                    echo "ECR Target Image: ${env.IMAGE_URI}"
                }
            }
        }

        stage('Checkout SCM') {
            steps {
                echo '=== Bước 2: Kéo mã nguồn từ GitHub Repository ==='
                checkout scm
            }
        }

        stage('DevSecOps: Secret Scanning (Gitleaks)') {
            steps {
                echo '=== Bước 3: Quét lộ lọt Secret / Credentials / API Keys với Gitleaks ==='
                catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE') {
                    sh '''
                        mkdir -p reports
                        gitleaks detect \
                            --source=. \
                            --verbose \
                            --no-git \
                            --redact \
                            --report-format json \
                            --report-path reports/gitleaks-report.json
                    '''
                }
                archiveArtifacts artifacts: 'reports/gitleaks-report.json', allowEmptyArchive: true
            }
        }

        stage('Build & Test Application (Maven)') {
            steps {
                echo '=== Bước 4: Biên dịch mã nguồn & Chạy Tests với Maven Wrapper (Java 22) ==='
                sh 'java -version'
                sh 'chmod +x ./mvnw'
                // Chỉ gọi package (đã tự động bao gồm phase test 1 lần, không bị chạy lặp)
                sh './mvnw clean package -Dspring.profiles.active=test'
            }
        }

        stage('DevSecOps: Static Code Analysis (SonarQube)') {
            steps {
                echo '=== Bước 5: Phân tích chất lượng mã nguồn & Lỗ hổng SAST với SonarQube ==='
                catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE') {
                    // Sử dụng Credential loại "Secret text" tên 'sonarqube-token' trong Jenkins
                    withCredentials([string(credentialsId: 'sonarqube-token', variable: 'SONAR_TOKEN')]) {
                        sh '''
                            ./mvnw org.sonarsource.scanner.maven:sonar-maven-plugin:sonar \
                                -Dsonar.host.url=${SONAR_URL} \
                                -Dsonar.token=${SONAR_TOKEN} \
                                -Dsonar.projectKey=rentops-backend \
                                -Dsonar.projectName=rentops-backend
                        '''
                    }
                }
            }
        }

        stage('Docker Build & Tag') {
            steps {
                echo '=== Bước 6: Đóng gói Docker Container Image ==='
                sh """
                    rm -rf reports
                    docker build \
                        -t ${env.IMAGE_URI}:${env.BUILD_NUMBER} \
                        -t ${env.IMAGE_URI}:latest .
                """
            }
        }

        stage('DevSecOps: Container Vulnerability Scan (Trivy)') {
            steps {
                echo '=== Bước 7: Quét lỗ hổng bảo mật Docker Image với Trivy ==='
                sh """
                    mkdir -p reports
                    trivy image \
                        --severity HIGH,CRITICAL \
                        --format table \
                        --output reports/trivy-report.txt \
                        --exit-code 0 \
                        ${env.IMAGE_URI}:${env.BUILD_NUMBER}
                    cat reports/trivy-report.txt
                """
                archiveArtifacts artifacts: 'reports/trivy-report.txt', allowEmptyArchive: true
            }
        }

        stage('Push to AWS ECR') {
            steps {
                echo '=== Bước 8: Đăng nhập ECR và đẩy Docker Image ==='
                sh """
                    aws ecr get-login-password --region ${env.AWS_REGION} --no-cli-pager | \
                        docker login --username AWS --password-stdin ${env.ECR_REGISTRY}
                    docker push ${env.IMAGE_URI}:${env.BUILD_NUMBER}
                    docker push ${env.IMAGE_URI}:latest
                """
            }
        }

        stage('Deploy to ECS Fargate') {
            steps {
                echo '=== Bước 9: Cập nhật ECS Fargate Service (Desired Count = 2) ==='
                sh """
                    aws ecs update-service \
                        --cluster ${env.ECS_CLUSTER} \
                        --service ${env.ECS_SERVICE} \
                        --desired-count ${env.DESIRED_COUNT} \
                        --force-new-deployment \
                        --region ${env.AWS_REGION} \
                        --no-cli-pager \
                        --query 'service.{serviceName:serviceName,status:status,desiredCount:desiredCount}'
                """
            }
        }

        stage('Verify Deployment') {
            steps {
                echo '=== Bước 10: Chờ ECS Fargate Service đạt trạng thái ổn định (Steady State) ==='
                sh """
                    aws ecs wait services-stable \
                        --cluster ${env.ECS_CLUSTER} \
                        --services ${env.ECS_SERVICE} \
                        --region ${env.AWS_REGION} \
                        --no-cli-pager
                """
                echo 'Triển khai thành công! Backend API hiện đã hoạt động an toàn tại https://api.rentops.cloud'
            }
        }
    }

    post {
        always {
            echo '=== Dọn dẹp Workspace & Docker Cache chống đầy ổ cứng 40 GB ==='
            sh """
                rm -rf reports || true
                docker rmi ${env.IMAGE_URI}:${env.BUILD_NUMBER} || true
                docker image prune -f || true
                docker builder prune --keep-storage 5GB -f || true
            """
        }
        success {
            echo 'DevSecOps Pipeline CI/CD hoàn tất thành công 100%!'
        }
        failure {
            echo 'Pipeline gặp lỗi. Vui lòng kiểm tra log chi tiết từng Stage!'
        }
    }
}
